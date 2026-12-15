from main import app
from auth import router
from admin import router as admin_router
app.include_router(router)
app.include_router(admin_router)

from receipts import router as receipts_router
app.include_router(receipts_router)
