"""Validate Compose without starting containers or loading a developer's .env."""
import json
import os
from pathlib import Path
import subprocess
import unittest


ROOT = Path(__file__).resolve().parents[1]
SETTINGS = {
    "JWT_SECRET": "local-test-" + "a" * 32,
    "NEON_JWT_SECRET": "cloud-test-" + "b" * 32,
}
for service in ("main", "auth"):
    prefix = service.upper() + "_DB_"
    SETTINGS[prefix + "URL"] = f"jdbc:postgresql://db.invalid:5432/{service}_db"
    SETTINGS[prefix + "USERNAME"] = service
    SETTINGS[prefix + "PASSWORD"] = "test-only"


def render(neon, missing=None):
    args = ["docker", "compose", "--env-file", ".env.example",
            "-f", "docker-compose.yml", "-f", "compose.cogoal-local.yaml"]
    if neon:
        args.extend(["-f", "docker-compose.neon.yml"])
    env = {**os.environ, **SETTINGS}
    for key in ("COMPOSE_PROFILES", "COMPOSE_FILE", "COMPOSE_PATH_SEPARATOR"):
        env.pop(key, None)
    if missing:
        env[missing] = ""
    return subprocess.run(
        [*args, "config", "--format", "json"], cwd=ROOT, env=env,
        capture_output=True, text=True, encoding="utf-8",
    )


class ComposeModes(unittest.TestCase):
    def test_switch_isolates_the_two_environments(self):
        local, cloud = (json.loads(render(mode).stdout)["services"] for mode in (False, True))
        for name in ("postgres", "auth-db-init"):
            self.assertIn(name, local)
            self.assertNotIn(name, cloud)
        for name, prefix, db in (("auth", "AUTH", "cg-auth"), ("cogoal-main", "MAIN", "CoGoal")):
            before, after = (s[name]["environment"] for s in (local, cloud))
            self.assertEqual(before["DB_URL"], "jdbc:postgresql://postgres:5432/" + db)
            self.assertEqual(before["JWT_SECRET"], SETTINGS["JWT_SECRET"])
            self.assertEqual(after["JWT_SECRET"], SETTINGS["NEON_JWT_SECRET"])
            for key in ("DB_URL", "DB_USERNAME", "DB_PASSWORD"):
                self.assertEqual(after[key], SETTINGS[prefix + "_" + key])
            self.assertNotEqual(before["KAFKA_PROFILE_TOPIC"], after["KAFKA_PROFILE_TOPIC"])
            self.assertEqual(after["KAFKA_PROFILE_TOPIC"], cloud["auth"]["environment"]["KAFKA_PROFILE_TOPIC"])
        self.assertEqual(cloud["frontend"]["build"]["args"]["VITE_STORAGE_SCOPE"], "neon")
        self.assertEqual(cloud["cogoal-main"]["environment"]["SPRING_PROFILES_ACTIVE"], "demo-deposits")

    def test_no_local_fallback_for_incomplete_neon_config(self):
        for key in SETTINGS.keys() - {"JWT_SECRET"}:
            with self.subTest(missing=key):
                result = render(True, missing=key)
                self.assertNotEqual(result.returncode, 0)
                self.assertIn(key, result.stderr)


if __name__ == "__main__":
    unittest.main()
