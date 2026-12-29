"""A stand-in for Home Assistant with one aircond, for the tests only: ha.py PORT. /calls lists the services that were called."""
import json, sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
S = {"entity_id": "climate.bilik", "state": "cool", "attributes": {"friendly_name": "Bilik Tidur", "min_temp": 16, "max_temp": 30, "temperature": 22, "fan_mode": "Low",
     "hvac_modes": ["off", "auto", "cool", "dry", "fan_only"], "fan_modes": ["Auto", "Low", "Medium", "High"]}}
CALLS = []
class H(BaseHTTPRequestHandler):
    def out(self, code, body):
        b = (body if isinstance(body, str) else json.dumps(body)).encode(); self.send_response(code); self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
    def log_message(self, *a): pass
    def do_GET(self):
        if self.path == "/calls": return self.out(200, " ".join(CALLS))
        if self.path == "/state": return self.out(200, "%s %s %s" % (S["state"], S["attributes"]["temperature"], S["attributes"]["fan_mode"]))
        if self.headers.get("Authorization") != "Bearer good": return self.out(401, "401: Unauthorized")
        if self.path == "/api/states": return self.out(200, [{"entity_id": "light.x", "state": "on", "attributes": {}}, S])
        if self.path == "/api/states/climate.bilik": return self.out(200, S)
        self.out(404, {"message": "Entity not found."})
    def do_POST(self):
        d = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        if self.headers.get("Authorization") != "Bearer good": return self.out(401, "")
        n = self.path.split("/")[-1]; CALLS.append(n)
        if n == "set_hvac_mode": S["state"] = d["hvac_mode"]
        else: S["attributes"][{"set_temperature": "temperature", "set_fan_mode": "fan_mode"}[n]] = d[{"set_temperature": "temperature", "set_fan_mode": "fan_mode"}[n]]
        self.out(200, [S])
ThreadingHTTPServer(("0.0.0.0", int(sys.argv[1])), H).serve_forever()
