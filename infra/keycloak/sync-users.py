#!/usr/bin/env python3
"""Local dev only: create a Keycloak user (username = UserAccountId) for every BC-01 account that has none.

Accounts created while the stub identity provider was active (for example by infra/seed/seed-via-api.py) have no
Keycloak user, so they cannot log in once the Keycloak adapter is on. This copies them: password Demo#12345 (the
seed password), email from the account, firstName/lastName placeholders, and the `amr` attribute for accounts with
the ADMIN role (demo MFA claim, see RUNBOOK 2a). Safe to run twice. Standard library only.

Env: KC_URL (default http://localhost:8180), PG_CONTAINER (default jobsite-local-postgres-1), KC_PASSWORD.
"""
import json
import os
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request

KC = os.environ.get("KC_URL", "http://localhost:8180")
PG = os.environ.get("PG_CONTAINER", "jobsite-local-postgres-1")
PASSWORD = os.environ.get("KC_PASSWORD", "Demo#12345")
REALM = "jobsite"


def call(method, url, token=None, body=None, form=None):
    data = None
    headers = {}
    if form is not None:
        data = urllib.parse.urlencode(form).encode()
        headers["Content-Type"] = "application/x-www-form-urlencoded"
    elif body is not None:
        data = json.dumps(body).encode()
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(url, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            raw = r.read()
            return r.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode()[:300]


def psql(sql):
    out = subprocess.run(
        ["docker", "exec", PG, "psql", "-U", "jobsite", "-d", "jobsite", "-tA", "-F", "|", "-c", sql],
        check=True, capture_output=True, text=True).stdout
    return [line.split("|") for line in out.splitlines() if line]


def main():
    status, tok = call("POST", f"{KC}/realms/master/protocol/openid-connect/token",
                       form={"grant_type": "password", "client_id": "admin-cli", "username": "admin", "password": "admin"})
    if status != 200:
        sys.exit(f"cannot get a Keycloak admin token: {status} {tok}")
    token = tok["access_token"]
    rows = psql("select a.user_account_id, a.email, coalesce(string_agg(r.role, ','), '') "
                "from identity_access.user_account a left join identity_access.role_assignment r "
                "on r.user_account_id = a.user_account_id where a.purged_at is null group by 1, 2 order by 1")
    created = skipped = failed = 0
    for uid, email, roles in rows:
        s, found = call("GET", f"{KC}/admin/realms/{REALM}/users?username={uid}&exact=true", token)
        if s == 200 and found:
            skipped += 1
            continue
        rep = {"username": uid, "email": email, "enabled": True, "emailVerified": True,
               "firstName": "JobSite", "lastName": "User",
               "credentials": [{"type": "password", "value": PASSWORD, "temporary": False}]}
        if "ADMIN" in roles.split(","):
            rep["attributes"] = {"amr": ["pwd", "mfa"]}
        s, body = call("POST", f"{KC}/admin/realms/{REALM}/users", token, body=rep)
        if s == 201:
            created += 1
        else:
            failed += 1
            print(f"failed {uid}: {s} {body}")
    print(f"accounts: {len(rows)}, created in Keycloak: {created}, already there: {skipped}, failed: {failed}")
    sys.exit(1 if failed else 0)


main()
