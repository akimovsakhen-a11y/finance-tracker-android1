from fastapi import APIRouter, Depends, HTTPException
from fastapi.responses import HTMLResponse
from pydantic import BaseModel
from auth import current_user, db

router = APIRouter()
def admin(user=Depends(current_user)):
    if user["role"] != "admin":
        raise HTTPException(403,"Administrator required")
    return user

@router.get("/v1/admin/users")
def users(user=Depends(admin)):
    with db() as conn:
        rows=conn.execute("SELECT id,email,role,blocked,created_at FROM users ORDER BY id DESC LIMIT 200").fetchall()
    return [{"id":r[0],"email":r[1],"role":r[2],"blocked":r[3],"created_at":r[4]} for r in rows]

@router.get("/v1/admin/stats")
def stats(user=Depends(admin)):
    with db() as conn:
        r=conn.execute("SELECT count(*),count(*) FILTER (WHERE blocked),count(*) FILTER (WHERE role='admin') FROM users").fetchone()
    return {"users":r[0],"blocked":r[1],"admins":r[2]}

class Block(BaseModel):
    blocked: bool

@router.patch("/v1/admin/users/{uid}")
def block(uid:int,data:Block,user=Depends(admin)):
    with db() as conn:
        row=conn.execute("UPDATE users SET blocked=%s WHERE id=%s AND role='user' RETURNING id",(data.blocked,uid)).fetchone()
        if not row: raise HTTPException(404,"User not found or protected")
        conn.execute("INSERT INTO admin_audit(actor_id,target_id,action) VALUES (%s,%s,%s)",(user["id"],uid,"block" if data.blocked else "unblock"))
        if data.blocked: conn.execute("DELETE FROM sessions WHERE user_id=%s",(uid,))
    return {"id":uid,"blocked":data.blocked}

@router.get("/admin",response_class=HTMLResponse)
def page():
    from pathlib import Path
    return HTMLResponse(Path(__file__).with_name("admin.html").read_text(),headers={"Cache-Control":"no-store","X-Frame-Options":"DENY","Referrer-Policy":"no-referrer","Content-Security-Policy":"default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"})

@router.get("/admin.js")
def js():
    from pathlib import Path
    from fastapi.responses import Response
    return Response(Path(__file__).with_name("admin.js").read_text(),media_type="application/javascript")
@router.get("/admin.css")
def css():
    from pathlib import Path
    from fastapi.responses import Response
    return Response(Path(__file__).with_name("admin.css").read_text(),media_type="text/css")

@router.post("/v1/admin/users/{uid}/revoke-sessions")
def revoke_sessions(uid:int,user=Depends(admin)):
    with db() as conn:
        row=conn.execute("SELECT id FROM users WHERE id=%s AND role='user'",(uid,)).fetchone()
        if not row: raise HTTPException(404,"User not found or protected")
        count=conn.execute("DELETE FROM sessions WHERE user_id=%s",(uid,)).rowcount
        conn.execute("INSERT INTO admin_audit(actor_id,target_id,action) VALUES (%s,%s,%s)",(user["id"],uid,"revoke_sessions"))
    return {"revoked":count}

@router.get("/v1/admin/audit")
def audit(user=Depends(admin)):
    with db() as conn:
        rows=conn.execute("SELECT actor_id,target_id,action,created_at FROM admin_audit ORDER BY id DESC LIMIT 100").fetchall()
    return [{"actor":r[0],"target":r[1],"action":r[2],"time":r[3]} for r in rows]
