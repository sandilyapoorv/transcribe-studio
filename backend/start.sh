#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

if ! command -v uv >/dev/null 2>&1; then
  echo "Error: 'uv' is required to run this backend."
  exit 1
fi

PORT="${PORT:-8000}"
LAN_IP=$(.venv/bin/python -c "from app.config import get_lan_ip; print(get_lan_ip())" 2>/dev/null || hostname -I | awk '{print $1}')

echo "========================================================"
echo "  Transcribe Studio Local Backend"
echo "  Local URL : http://127.0.0.1:${PORT}"
echo "  Phone URL : http://${LAN_IP}:${PORT}"
echo "  APK Link  : http://${LAN_IP}:${PORT}/download/apk"
echo "  API Docs  : http://127.0.0.1:${PORT}/docs"
echo "========================================================"

.venv/bin/python -c "
import qrcode
qr = qrcode.QRCode(border=1)
qr.add_data('http://${LAN_IP}:${PORT}/download/apk')
qr.print_ascii(invert=True)
" 2>/dev/null || true

exec .venv/bin/uvicorn app.main:app --host 0.0.0.0 --port "${PORT}"
