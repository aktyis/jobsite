#!/usr/bin/env bash
# Local dev only. Lets the confidential client jobsite-iam impersonate users (token exchange with
# requested_subject), which the BC-01 Keycloak adapter uses to issue tokens after a login.
# Needs Keycloak started with --features=token-exchange,admin-fine-grained-authz. Safe to run twice.
set -euo pipefail
KC="${KC_URL:-http://localhost:8180}"
R="$KC/admin/realms/jobsite"
tok=$(curl -fsS -d grant_type=password -d client_id=admin-cli -d username=admin -d password=admin \
  "$KC/realms/master/protocol/openid-connect/token" | python3 -c 'import json,sys;print(json.load(sys.stdin)["access_token"])')
H=(-H "Authorization: Bearer $tok" -H "Content-Type: application/json")
perms=$(curl -fsS "${H[@]}" -X PUT "$R/users-management-permissions" -d '{"enabled":true}')
imp=$(echo "$perms" | python3 -c 'import json,sys;print(json.load(sys.stdin)["scopePermissions"]["impersonate"])')
rm=$(curl -fsS "${H[@]}" "$R/clients?clientId=realm-management" | python3 -c 'import json,sys;print(json.load(sys.stdin)[0]["id"])')
iam=$(curl -fsS "${H[@]}" "$R/clients?clientId=jobsite-iam" | python3 -c 'import json,sys;print(json.load(sys.stdin)[0]["id"])')
pol=$(curl -fsS "${H[@]}" "$R/clients/$rm/authz/resource-server/policy?name=jobsite-iam-impersonation" \
  | python3 -c 'import json,sys;d=json.load(sys.stdin);print(d[0]["id"] if d else "")')
if [ -z "$pol" ]; then
  pol=$(curl -fsS "${H[@]}" -X POST "$R/clients/$rm/authz/resource-server/policy/client" \
    -d "{\"name\":\"jobsite-iam-impersonation\",\"logic\":\"POSITIVE\",\"decisionStrategy\":\"UNANIMOUS\",\"clients\":[\"$iam\"]}" \
    | python3 -c 'import json,sys;print(json.load(sys.stdin)["id"])')
fi
cur=$(curl -fsS "${H[@]}" "$R/clients/$rm/authz/resource-server/permission/scope/$imp")
upd=$(echo "$cur" | python3 -c "import json,sys;d=json.load(sys.stdin);d['policies']=['$pol'];print(json.dumps(d))")
curl -fsS "${H[@]}" -X PUT "$R/clients/$rm/authz/resource-server/permission/scope/$imp" -d "$upd" >/dev/null
echo "impersonation permission granted to jobsite-iam"
