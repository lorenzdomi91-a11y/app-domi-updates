"""Invia una notifica push (Firebase Cloud Messaging) per ogni offerta nuova del feed.

Uso: python3 push_offerte.py <feed_precedente.json> <feed_nuovo.json>
La chiave dell'account di servizio Firebase arriva dalla variabile FCM_SERVICE_ACCOUNT
(secret di GitHub). I telefoni sono iscritti all'argomento "offerte" e filtrano da soli
(categorie, sconto minimo, parole chiave, ore di silenzio).
"""
import json
import os
import re
import sys
import time

TOPIC = "offerte"
MAX_PER_RUN = 40            # sicurezza: niente raffiche (es. canale appena aggiunto)
MAX_AGE_MS = 3 * 3600_000   # post più vecchi di 3 ore non sono "nuovi"
ASIN_RE = re.compile(r"/(?:dp|gp/product|gp/aw/d|ASIN)/([A-Z0-9]{10})", re.I)


def load(path):
    try:
        with open(path, encoding="utf-8") as f:
            data = json.load(f)
        return data.get("offers", [])
    except Exception:
        return None


def product_key(offer):
    m = ASIN_RE.search(offer.get("amazonUrl", ""))
    product = ("ASIN_" + m.group(1).upper()) if m else ("ID_" + offer.get("id", ""))
    return product + "|" + offer.get("discountedPrice", "")


def new_offers(previous, current, now_ms):
    seen_ids = {o.get("id") for o in previous}
    seen_keys = {product_key(o) for o in previous}
    result, keys = [], set()
    for o in sorted(current, key=lambda x: x.get("timestamp", 0)):
        k = product_key(o)
        if o.get("id") in seen_ids or k in seen_keys or k in keys:
            continue
        if now_ms - o.get("timestamp", 0) > MAX_AGE_MS:
            continue
        keys.add(k)
        result.append(o)
    return result[-MAX_PER_RUN:]


def payload(offer):
    def s(v, limit=300):
        return "" if v is None else str(v)[:limit]
    return {
        "id": s(offer.get("id")),
        "title": s(offer.get("title"), 200),
        "price": s(offer.get("discountedPrice")),
        "original": s(offer.get("originalPrice")),
        "percent": s(offer.get("discountPercentage")),
        "category": s(offer.get("category")),
        "url": s(offer.get("amazonUrl"), 500),
        "image": s(offer.get("imageUrl"), 600),
        "source": s(offer.get("source")),
        "coupon": s(offer.get("couponCode")),
        "ts": s(offer.get("timestamp")),
    }


def main():
    prev_path, cur_path = sys.argv[1], sys.argv[2]
    previous, current = load(prev_path), load(cur_path)
    if previous is None or current is None:
        print("Push: manca il feed precedente o quello nuovo, niente invio (primo giro)")
        return
    offers = new_offers(previous, current, int(time.time() * 1000))
    print(f"Push: {len(offers)} offerte nuove")
    if not offers:
        return

    info = json.loads(os.environ["FCM_SERVICE_ACCOUNT"])
    from google.oauth2 import service_account
    import google.auth.transport.requests
    import requests

    creds = service_account.Credentials.from_service_account_info(
        info, scopes=["https://www.googleapis.com/auth/firebase.messaging"])
    creds.refresh(google.auth.transport.requests.Request())
    url = f"https://fcm.googleapis.com/v1/projects/{info['project_id']}/messages:send"
    headers = {"Authorization": f"Bearer {creds.token}"}

    sent = 0
    for o in offers:
        body = {"message": {
            "topic": TOPIC,
            "data": payload(o),
            "android": {"priority": "high", "ttl": "3600s"},
        }}
        r = requests.post(url, json=body, headers=headers, timeout=15)
        if r.status_code == 200:
            sent += 1
        else:
            print(f"Push: errore {r.status_code} per {o.get('id')}: {r.text[:200]}")
    print(f"Push: inviate {sent}/{len(offers)}")


if __name__ == "__main__":
    main()
