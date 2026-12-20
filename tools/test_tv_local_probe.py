import http.server
import json
import threading
import unittest
from unittest.mock import patch

import tv_local_probe as probe


class ProbeTest(unittest.TestCase):
    def test_v1_and_v2_signatures(self):
        with patch.object(probe, "read_info", return_value=(200, {"healthy": True, "version": "1.19.4"})):
            self.assertEqual(("v1", "1.19.4"), probe.identify(4096))
        with patch.object(probe, "read_info", side_effect=[(404, None), (200, {"version": "2.0.31", "urls": []})]):
            self.assertEqual(("v2", "2.0.31"), probe.identify(4096))

    def test_fails_closed_on_wrong_or_malformed_responses(self):
        with patch.object(probe, "read_info", side_effect=[(200, {"healthy": False, "version": "1"}), (200, {"version": "2"})]):
            self.assertEqual(("unknown", None), probe.identify(4096))
        with patch.object(probe, "read_info", return_value=(None, None)):
            self.assertEqual(("unreachable", None), probe.identify(4096))
        with patch.object(probe, "read_info", return_value=(401, None)):
            self.assertEqual(("auth", None), probe.identify(4096))

    def test_rejects_untrusted_versions(self):
        with patch.object(probe, "read_info", side_effect=[(200, {"healthy": True, "version": "\x1b[2J"}), (404, None)]):
            self.assertEqual(("unknown", None), probe.identify(4096))

    def test_does_not_follow_redirect_or_leak_authorization(self):
        seen = []
        class Handler(http.server.BaseHTTPRequestHandler):
            def do_GET(self):
                seen.append((self.path, self.headers.get("Authorization")))
                if self.path == "/global/health":
                    self.send_response(302)
                    self.send_header("Location", "/leaked")
                    self.end_headers()
                else:
                    self.send_response(404)
                    self.end_headers()
            def log_message(self, *_):
                pass
        server = http.server.HTTPServer(("127.0.0.1", 0), Handler)
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            self.assertEqual(("unknown", None), probe.identify(server.server_port, "test-password"))
            self.assertEqual(["/global/health", "/api/info"], [path for path, _ in seen])
            self.assertTrue(all(auth.startswith("Basic ") for _, auth in seen))
        finally:
            server.shutdown()
            thread.join()
            server.server_close()

    def test_rejects_oversized_json(self):
        class Handler(http.server.BaseHTTPRequestHandler):
            def do_GET(self):
                self.send_response(200)
                self.end_headers()
                self.wfile.write(json.dumps({"version": "2", "urls": [], "extra": "x" * probe.MAX_RESPONSE}).encode())
            def log_message(self, *_):
                pass
        server = http.server.HTTPServer(("127.0.0.1", 0), Handler)
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            self.assertEqual((200, None), probe.read_info(server.server_port, "/api/info"))
        finally:
            server.shutdown()
            thread.join()
            server.server_close()


if __name__ == "__main__":
    unittest.main()
