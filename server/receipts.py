from fastapi import APIRouter, Depends, HTTPException, Request
from auth import current_user
import asyncio, tempfile, pathlib, re
router=APIRouter()
@router.post("/v1/receipts/ocr")
async def ocr(request:Request,user=Depends(current_user)):
    data=bytearray()
    async for chunk in request.stream():
        data.extend(chunk)
        if len(data)>8*1024*1024: raise HTTPException(413,"Image too large")
    if not (data.startswith(b"\xff\xd8") or data.startswith(b"\x89PNG\r\n\x1a\n")): raise HTTPException(415,"JPEG or PNG required")
    with tempfile.TemporaryDirectory() as d:
        path=pathlib.Path(d)/"receipt"
        path.write_bytes(data)
        proc=await asyncio.create_subprocess_exec("tesseract",str(path),"stdout","-l","rus+eng",stdout=asyncio.subprocess.PIPE,stderr=asyncio.subprocess.DEVNULL)
        try: out,_=await asyncio.wait_for(proc.communicate(),25)
        except asyncio.TimeoutError:
            proc.kill(); await proc.wait(); raise HTTPException(422,"OCR timeout")
        if proc.returncode: raise HTTPException(422,"Image recognition failed")
    text=out.decode("utf-8",errors="replace")
    return {"text":text,"review_required":True}
