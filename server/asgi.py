from main import app
from auth import router
app.include_router(router)
