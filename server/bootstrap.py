import sys, getpass
from pathlib import Path
from auth import db, hasher
from email_validator import validate_email

if sys.argv[1:] == ["migrate"]:
    with db() as conn:
        conn.execute(Path(__file__).with_name("schema.sql").read_text())
elif sys.argv[1:] == ["admin"]:
    email=validate_email(input("Admin email: "),check_deliverability=False).normalized.lower()
    password=getpass.getpass("Admin password (12+ characters): ")
    if not 12<=len(password)<=128: raise SystemExit("Invalid password length")
    if password!=getpass.getpass("Repeat password: "): raise SystemExit("Passwords differ")
    with db() as conn:
        row=conn.execute("INSERT INTO users(email,password_hash,role) VALUES (%s,%s,'admin') ON CONFLICT(email) DO NOTHING RETURNING id",(email,hasher.hash(password))).fetchone()
        if not row: raise SystemExit("Account already exists; no privileges changed")
    print("Administrator created")
else:
    raise SystemExit("Use migrate or admin")
