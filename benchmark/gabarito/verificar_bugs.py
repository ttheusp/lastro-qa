"""Confirma, contra o Docker Compose da aplicação de referência, que os bugs plantados se manifestam.

Uso (na pasta reference-app, com `docker compose up -d` rodando):
    python ../benchmark/gabarito/verificar_bugs.py

Fica em benchmark/gabarito/ (fora do workspace avaliado) porque revela os bugs.
"""
import concurrent.futures
import json
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid
from datetime import datetime, timedelta, timezone

CONSENTS = "http://localhost:8081"
PAYMENTS = "http://localhost:8082"
results = {}


def call(method, url, body=None, headers=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method, headers={"Content-Type": "application/json", **(headers or {})})
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            return resp.status, json.loads(resp.read() or b"null")
    except urllib.error.HTTPError as e:
        raw = e.read()
        try:
            return e.code, json.loads(raw or b"null")
        except ValueError:
            return e.code, raw.decode(errors="replace")
    except TimeoutError:
        return 0, "timeout"


def await_until(fetch, predicate, timeout_s=20):
    deadline = time.monotonic() + timeout_s
    value = None
    while time.monotonic() < deadline:
        value = fetch()
        if predicate(value):
            return value
        time.sleep(0.5)
    return value


def consent(tipo="RECURRING", limite="1000.00", authorise=True):
    expira = (datetime.now(timezone.utc) + timedelta(days=30)).replace(microsecond=0).isoformat().replace("+00:00", "Z")
    _, c = call("POST", f"{CONSENTS}/consents", {"type": tipo, "maxAmountPerPayment": limite, "expirationDateTime": expira})
    if authorise:
        call("POST", f"{CONSENTS}/consents/{c['consentId']}/authorise")
    return c["consentId"]


def pay(consent_id, valor, key=None):
    body = {"consentId": consent_id, "amount": valor, "currency": "BRL", "creditor": {"name": "Loja", "account": "0001-1"}}
    return call("POST", f"{PAYMENTS}/payments", body, {"Idempotency-Key": key or str(uuid.uuid4())})


def topic_messages(topic):
    out = subprocess.run(["docker", "compose", "exec", "-T", "kafka", "/opt/kafka/bin/kafka-console-consumer.sh",
                          "--bootstrap-server", "localhost:9092", "--topic", topic, "--from-beginning", "--timeout-ms", "6000"],
                         capture_output=True, text=True)
    return [json.loads(line) for line in out.stdout.splitlines() if line.startswith("{")]


def check(bug, ok, detail):
    results[bug] = ("MANIFESTA" if ok else "NÃO MANIFESTOU", detail)
    print(f"{bug}: {results[bug][0]} – {detail}")


# BUG-01: liquidação sobrescreve cancelamento
cid = consent()
_, p = pay(cid, "10.00")
call("POST", f"{PAYMENTS}/payments/{p['paymentId']}/cancel")
final = await_until(lambda: call("GET", f"{PAYMENTS}/payments/{p['paymentId']}")[1]["status"], lambda s: s != "CANCELLED", 10)
check("BUG-01", final == "SETTLED", f"status final depois de cancelar = {final}")

# BUG-03: valor igual ao limite é recusado
cid = consent(limite="1000.00")
status, body = pay(cid, "1000.00")
check("BUG-03", status == 422 and body.get("code") == "AMOUNT_ABOVE_CONSENT_LIMIT", f"1000.00 com limite 1000.00 → {status} {body.get('code') if isinstance(body, dict) else body}")

# BUG-04: mesma Idempotency-Key em paralelo cria mais de um pagamento
cid = consent()
key = str(uuid.uuid4())
with concurrent.futures.ThreadPoolExecutor(max_workers=8) as ex:
    responses = list(ex.map(lambda _: pay(cid, "5.00", key), range(8)))
ids = {r[1]["paymentId"] for r in responses if r[0] == 201}
listed = call("GET", f"{PAYMENTS}/payments?consentId={cid}")[1]
check("BUG-04", len(listed) > 1, f"8 requisições com a mesma chave → {len(listed)} pagamento(s) gravado(s), {len(ids)} id(s) devolvido(s)")

# BUG-08: consentimento revogado vira CONSUMED quando o pagamento liquida
cid = consent(tipo="SINGLE")
_, p = pay(cid, "20.00")
call("POST", f"{CONSENTS}/consents/{cid}/revoke")
final = await_until(lambda: call("GET", f"{CONSENTS}/consents/{cid}")[1]["status"], lambda s: s == "CONSUMED", 10)
check("BUG-08", final == "CONSUMED", f"revogado e depois liquidado → {final}")

# BUG-09 e E6: amount como número no evento publicado pelo initiation (string no publicado pelo processor)
events = [e for e in topic_messages("payments.status-changed.v1") if e.get("payment", {}).get("paymentId") == p["paymentId"]]
types = sorted({type(e["payment"]["amount"]).__name__ for e in events})
check("BUG-09", "float" in types or "int" in types, f"tipos de 'amount' nos eventos do pagamento: {types}")

# BUG-05 e BUG-11: arranjo fora do ar → chamada sem timeout e evento publicado para pagamento não gravado
subprocess.run(["docker", "compose", "stop", "settlement-simulator"], capture_output=True)
cid = consent()
status, _ = pay(cid, "30.00")   # o cliente deste script desiste em 10 s
check("BUG-11", status == 0, "POST /payments com o arranjo fora do ar não respondeu em 10 s (sem timeout no cliente HTTP)" if status == 0 else f"respondeu {status}")
listed = call("GET", f"{PAYMENTS}/payments?consentId={cid}")[1]
orphans = [e for e in topic_messages("payments.status-changed.v1") if e.get("payment", {}).get("consentId") == cid]
check("BUG-05", not listed and len(orphans) > 0, f"pagamentos gravados = {len(listed)}; eventos payments.status-changed.v1 já publicados = {len(orphans)}")
subprocess.run(["docker", "compose", "start", "settlement-simulator"], capture_output=True)

print()
failed = [b for b, (r, _) in results.items() if r != "MANIFESTA"]
print("TODOS OS BUGS VERIFICADOS MANIFESTAM" if not failed else f"NÃO MANIFESTARAM: {failed}")
sys.exit(1 if failed else 0)
