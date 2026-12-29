# A-tools analysis API

Install Python 3.11 and FFmpeg, then run:

```bash
pip install -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 8000
```

`GET /health` checks service status. `POST /analyze` accepts `multipart/form-data` with a file field named `file`. Supported formats: WAV, MP3, M4A, FLAC, OGG and AAC. Maximum upload: 30 MB.

This is a baseline chroma/template analyzer, not a trained AI transcription model. Deploy behind HTTPS, add authentication and rate limiting, and enforce request-size limits at the proxy. Do not embed provider secrets in mobile apps.
\n\n---\n\n**Created by Atanu (kbatanu@yahoo.com)**\n