// Caso 9 — ROPC (NO RECOMENDADO, anti-ejemplo)
import 'package:http/http.dart' as http;

Future<http.Response> ropc(String user, String pass) {
  return http.post(
    Uri.parse('http://localhost:8080/realms/idp/protocol/openid-connect/token'),
    body: {
      'grant_type': 'password',
      'client_id': 'apk-ropc',
      'username': user,
      'password': pass,
      'scope': 'openid',
    },
  );
}
