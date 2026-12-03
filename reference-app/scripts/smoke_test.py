"""Smoke test da aplicação de referência rodando no Docker Compose.

Uso:  python scripts/smoke_test.py   (com `docker compose up -d` já executado)

Exercita a jornada JOR-001 (consentimento único → pagamento → liquidação → consentimento consumido) e a rejeição pelo arranjo.
Não substitui os testes do framework (Fase 4): serve só para saber se o ambiente está de pé e o fluxo principal funciona.
Só usa a biblioteca padrão do Python.
"""
import json
import sys
import time
import urllib.error
import urllib.request
import uuid
from datetime import datetime, timedelta, timezone

CONSENTS = "http://localhost:8081"
PAYMENTS = "http://localhost:8082"


def call(method, url, body=None, headers=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method, headers={"Content-Type": "application/json", **(headers or {})})
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            return resp.status, json.loads(resp.read() or b"null")
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read() or b"null")


def await_value(fetch, expected, timeout_s=20):
    """Espera ativa com limite (equivalente ao Awaitility), sem espera fixa."""
    deadline = time.monotonic() + timeout_s
    last = None
    while time.monotonic() < deadline:
        last = fetch()
        if last == expected:
            return last
        time.sleep(0.5)
    raise AssertionError(f"esperado {expected!r}, último valor {last!r}")


def consentimento_autorizado(tipo, limite):
    expira = (datetime.now(timezone.utc) + timedelta(days=30)).replace(microsecond=0).isoformat().replace("+00:00", "Z")
    status, consent = call("POST", f"{CONSENTS}/consents", {"type": tipo, "maxAmountPerPayment": limite, "expirationDateTime": expira})
    assert status == 201, (status, consent)
    status, consent = call("POST", f"{CONSENTS}/consents/{consent['consentId']}/authorise")
    assert status == 200 and consent["status"] == "AUTHORISED", (status, consent)
    return consent["consentId"]


def pagamento(consent_id, valor):
    body = {"consentId": consent_id, "amount": valor, "currency": "BRL", "creditor": {"name": "Loja Exemplo", "account": "0001-12345-6"}}
    status, payment = call("POST", f"{PAYMENTS}/payments", body, {"Idempotency-Key": str(uuid.uuid4())})
    assert status == 201 and payment["status"] == "PENDING_SETTLEMENT", (status, payment)
    return payment["paymentId"]


def main():
    print("JOR-001: pagamento com consentimento único")
    consent_id = consentimento_autorizado("SINGLE", "1000.00")
    payment_id = pagamento(consent_id, "500.00")
    await_value(lambda: call("GET", f"{PAYMENTS}/payments/{payment_id}")[1]["status"], "SETTLED")
    await_value(lambda: call("GET", f"{CONSENTS}/consents/{consent_id}")[1]["status"], "CONSUMED")
    print("  ok: pagamento SETTLED e consentimento CONSUMED")

    print("Rejeição pelo arranjo (valor terminado em ,99)")
    consent_id = consentimento_autorizado("RECURRING", "1000.00")
    payment_id = pagamento(consent_id, "100.99")
    await_value(lambda: call("GET", f"{PAYMENTS}/payments/{payment_id}")[1]["status"], "REJECTED")
    reason = call("GET", f"{PAYMENTS}/payments/{payment_id}")[1]["statusReason"]
    assert reason == "Saldo insuficiente", reason
    print("  ok: pagamento REJECTED com motivo 'Saldo insuficiente'")
    print("SMOKE OK")


if __name__ == "__main__":
    try:
        main()
    except AssertionError as e:
        print("SMOKE FALHOU:", e)
        sys.exit(1)
