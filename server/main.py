import os
from abc import ABC, abstractmethod
from enum import Enum
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel

class Bank(str, Enum):
    sber = "sber"
    tbank = "tbank"
    vtb = "vtb"

class BankAdapter(ABC):
    @abstractmethod
    async def create_consent(self, user_id: str): ...
    @abstractmethod
    async def accounts(self, user_id: str): ...
    @abstractmethod
    async def transactions(self, user_id: str, account_id: str): ...
    @abstractmethod
    async def revoke(self, user_id: str): ...

class PendingPartnerAdapter(BankAdapter):
    def __init__(self, bank: Bank):
        self.bank = bank
    def unavailable(self):
        raise HTTPException(503, "Partner integration not approved or implemented")
    async def create_consent(self, user_id): self.unavailable()
    async def accounts(self, user_id): self.unavailable()
    async def transactions(self, user_id, account_id): self.unavailable()
    async def revoke(self, user_id): self.unavailable()

class SberAdapter(PendingPartnerAdapter):
    def __init__(self): super().__init__(Bank.sber)
class TBankAdapter(PendingPartnerAdapter):
    def __init__(self): super().__init__(Bank.tbank)
class VtbAdapter(PendingPartnerAdapter):
    def __init__(self): super().__init__(Bank.vtb)

adapters = {Bank.sber:SberAdapter(), Bank.tbank:TBankAdapter(), Bank.vtb:VtbAdapter()}
app = FastAPI(title="Finance Tracker Open Banking", version="0.1.0")
@app.get("/health")
def health(): return {"status":"ok","mode":"integration_scaffold"}
@app.get("/v1/banks")
def banks():
    return [{"id":b.value,"status":"partner_access_required","connected":False} for b in adapters]
# Fail closed: no financial endpoints are exposed until authenticated
# user identity, consent storage and bank-specific FAPI are implemented.
