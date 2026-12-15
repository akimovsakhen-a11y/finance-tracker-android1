import os, hashlib, secrets
from datetime import datetime, timedelta, timezone
from contextlib import contextmanager
import psycopg
from argon2 import PasswordHasher
from argon2.exceptions import VerificationError
from fastapi import APIRouter, HTTPException, Depends
from fastapi.security import HTTPBearer, HTTPAuthorizationCredentials
from pydantic import BaseModel, EmailStr, Field

router = APIRouter(prefix="/v1/auth")
hasher = PasswordHasher()
bearer = HTTPBearer(auto_error=False)

@contextmanager
def db():
    with psycopg.connect(os.environ["DATABASE_URL"]) as conn:
        yield conn

def digest(token):
    return hashlib.sha256(token.encode()).hexdigest()

class Credentials(BaseModel):
    email: EmailStr
    password: str = Field(min_length=12, max_length=128)

@router.post("/register", status_code=201)
def register(data: Credentials):
    with db() as conn:
        row = conn.execute("INSERT INTO users(email,password_hash) VALUES (%s,%s) ON CONFLICT(email) DO NOTHING RETURNING id", (data.email.lower(),hasher.hash(data.password))).fetchone()
        if not row:
            raise HTTPException(409,"Account already exists")
    return {"id":row[0]}

@router.post("/login")
def login(data: Credentials):
    with db() as conn:
        row = conn.execute("SELECT id,password_hash,blocked FROM users WHERE email=%s FOR UPDATE",(data.email.lower(),)).fetchone()
        try:
            valid = hasher.verify(row[1] if row else DUMMY_HASH,data.password)
        except VerificationError:
            valid = False
        if not row or not valid or row[2]:
            raise HTTPException(401,"Invalid credentials")
        token = secrets.token_urlsafe(32)
        conn.execute("INSERT INTO sessions(token_hash,user_id,expires_at) VALUES (%s,%s,%s)",(digest(token),row[0],datetime.now(timezone.utc)+timedelta(hours=12)))
    return {"access_token":token,"token_type":"bearer","expires_in":43200}

DUMMY_HASH = hasher.hash(secrets.token_urlsafe(32))

def current_user(credentials: HTTPAuthorizationCredentials = Depends(bearer)):
    if not credentials:
        raise HTTPException(401,"Authentication required")
    with db() as conn:
        row=conn.execute("SELECT u.id,u.email,u.role FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token_hash=%s AND s.expires_at>now() AND NOT u.blocked",(digest(credentials.credentials),)).fetchone()
    if not row:
        raise HTTPException(401,"Invalid session")
    return {"id":row[0],"email":row[1],"role":row[2]}

@router.get("/me")
def me(user=Depends(current_user)):
    return user

@router.post("/logout")
def logout(credentials: HTTPAuthorizationCredentials=Depends(bearer), user=Depends(current_user)):
    with db() as conn:
        conn.execute("DELETE FROM sessions WHERE token_hash=%s",(digest(credentials.credentials),))
    return {"status":"ok"}

class ResetStart(BaseModel):
    email: EmailStr
class ResetFinish(BaseModel):
    token: str = Field(min_length=32,max_length=128)
    password: str = Field(min_length=12,max_length=128)

@router.post("/reset/request")
def reset_request(data: ResetStart):
    import smtplib
    from email.message import EmailMessage
    if not os.getenv("SMTP_HOST") or not os.getenv("SMTP_FROM"):
        raise HTTPException(503,"Email service unavailable")
    token=secrets.token_urlsafe(32)
    with db() as conn:
        row=conn.execute("SELECT id FROM users WHERE email=%s AND NOT blocked FOR UPDATE",(data.email.lower(),)).fetchone()
        if row:
            existing=conn.execute("SELECT 1 FROM password_resets WHERE user_id=%s AND expires_at>now()+interval '14 minutes'",(row[0],)).fetchone()
            if existing: return {"status":"accepted"}
            conn.execute("DELETE FROM password_resets WHERE user_id=%s",(row[0],))
            conn.execute("INSERT INTO password_resets VALUES (%s,%s,now()+interval '15 minutes')",(digest(token),row[0]))
    if row:
        msg=EmailMessage()
        msg["From"]=os.environ["SMTP_FROM"]
        msg["To"]=data.email
        msg["Subject"]="Finance Tracker password reset"
        msg.set_content("Enter this code in the app within 15 minutes: "+token)
        try:
            with smtplib.SMTP_SSL(os.environ["SMTP_HOST"],int(os.getenv("SMTP_PORT","465")),timeout=10) as smtp:
                if os.getenv("SMTP_USER"): smtp.login(os.environ["SMTP_USER"],os.environ["SMTP_PASSWORD"])
                smtp.send_message(msg)
        except Exception:
            with db() as conn: conn.execute("DELETE FROM password_resets WHERE token_hash=%s",(digest(token),))
    return {"status":"accepted"}

@router.post("/reset/confirm")
def reset_confirm(data: ResetFinish):
    with db() as conn:
        row=conn.execute("DELETE FROM password_resets WHERE token_hash=%s AND expires_at>now() RETURNING user_id",(digest(data.token),)).fetchone()
        if not row: raise HTTPException(400,"Invalid or expired code")
        updated=conn.execute("UPDATE users SET password_hash=%s WHERE id=%s AND NOT blocked RETURNING id",(hasher.hash(data.password),row[0])).fetchone()
        if not updated: raise HTTPException(400,"Invalid or expired code")
        conn.execute("DELETE FROM sessions WHERE user_id=%s",(row[0],))
        conn.execute("DELETE FROM password_resets WHERE user_id=%s",(row[0],))
    return {"status":"ok"}
