// Caso 6 — Device Flow
import 'package:http/http.dart' as http;

Future<http.Response> deviceAuthorization() {
  return http.post(
    Uri.parse('http://localhost:8080/realms/idp/protocol/openid-connect/auth/device'),
    body: {'client_id': 'apk', 'scope': 'openid profile email'},
  );
}
// Después: sondear /token con grant_type
// urn:ietf:params:oauth:grant-type:device_code hasta salir de authorization_pending.
