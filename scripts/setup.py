"""Create local demo credentials without replacing an existing configuration."""
import secrets
from pathlib import Path

env = Path(__file__).resolve().parents[1] / ".env"
try:
    with env.open("x", encoding="utf-8") as file:
        env.chmod(0o600)
        for name in ("DB_PASSWORD", "ASHA_PASSWORD", "RAVI_PASSWORD"):
            file.write(f"{name}={secrets.token_urlsafe(24)}\n")
    print("Created .env. Open it locally to see your two shopper passwords.")
except FileExistsError:
    print("Kept your existing .env unchanged.")
