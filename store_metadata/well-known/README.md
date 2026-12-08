# Verified links (optional, for a future /app smart-download link)
Host these on https://www.nandhiapp.co.in (no redirects, Content-Type application/json):
- `/.well-known/assetlinks.json`  (use the SHA-256 from Play Console -> App integrity -> App signing key certificate)
- `/.well-known/apple-app-site-association` (replace REPLACE_TEAM_ID with your Apple Team ID)
The app currently registers no custom deep-link scheme, so nothing is hijackable. When you add App/Universal Links,
add an `android:autoVerify="true"` https intent-filter and the Associated Domains capability (`applinks:www.nandhiapp.co.in`).
