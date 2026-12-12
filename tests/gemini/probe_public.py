"""Read-only, unauthenticated upstream probe. Never proves account quota access."""
import datetime
import hashlib
import json
import urllib.parse
import urllib.request

variables = {"g1Request": {"entrypoints": ["GEMINI_USAGE_SETTINGS_UPGRADE_BANNER"]},
             "workspaceRequest": {"recommendationsForSurfaceRequests": []}}
url = "https://gemini.google.com/_/BardChatUi/graphql/schemas/GEMINI_WEB_GRAPHQL/executeQuery?"
url += urllib.parse.urlencode({"query_signature": "2/dWbCvkVB0X16r9NPnxifeOAAqdCqMf0xeWvau9yPy7g=",
                              "variables": json.dumps(variables, separators=(",", ":"))})
result = {"observed_at": datetime.datetime.now(datetime.timezone.utc).isoformat(),
          "authenticated": False}
try:
    request = urllib.request.Request(url, headers={"Accept": "application/json"})
    with urllib.request.urlopen(request, timeout=20) as response:
        raw = response.read(262145)
        result.update(status=response.status, host=urllib.parse.urlparse(response.url).hostname,
                      content_type=response.headers.get_content_type(),
                      allow_origin=response.headers.get("Access-Control-Allow-Origin"),
                      frame_options=response.headers.get("X-Frame-Options"),
                      response_sha256=hashlib.sha256(raw).hexdigest())
    if len(raw) > 262144:
        raise ValueError("oversize response")
    text = raw.decode().strip()
    if text.startswith(")]}'"):
        text = text[4:].lstrip()
    values = json.loads(text)
    viewers = [value["data"]["viewer"] for value in values
               if isinstance(value, dict) and isinstance(value.get("data"), dict)
               and "viewer" in value["data"]]
    result["viewer_is_null"] = len(viewers) == 1 and viewers[0] is None
    result["quota_claim_verified"] = False
except Exception as error:
    result["error_type"] = type(error).__name__
print(json.dumps(result, ensure_ascii=False, indent=2))
