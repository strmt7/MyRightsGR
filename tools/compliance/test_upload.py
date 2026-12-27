"""Exercise upload certificate matching on a small, short-lived test archive."""
from hashlib import sha256
import os
from pathlib import Path
import secrets
import subprocess
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile


class UploadTest(unittest.TestCase):
    def test_signed_unsigned_wrong_certificate_and_added_file(self):
        checker = Path(__file__).with_name("CheckUpload.java").resolve()
        with TemporaryDirectory() as temp:
            def run(*cmd, check=True):
                return subprocess.run(cmd, check=check, cwd=temp, capture_output=True, env=env)

            env = dict(os.environ, TEST_STORE_PASS=secrets.token_urlsafe(24))
            archive = Path(temp) / "fixture.aab"
            with ZipFile(archive, "w") as bundle:
                bundle.writestr("base/assets/example.txt", "fixture")
            flags = ("-keystore", "fixture.p12", "-storepass:env", "TEST_STORE_PASS")
            run("keytool", "-genkeypair", *flags, "-alias", "fixture", "-keyalg", "EC",
                "-groupname", "secp256r1", "-dname", "CN=Disposable", "-validity", "1")
            cert = run("keytool", "-exportcert", *flags, "-alias", "fixture").stdout
            expected = sha256(cert).hexdigest()
            run("javac", "-d", temp, str(checker))

            def accepted(fingerprint):
                return run("java", "-Xmx64m", "CheckUpload", str(archive), fingerprint, check=False).returncode == 0

            self.assertFalse(accepted(expected))
            run("jarsigner", *flags, str(archive), "fixture")
            self.assertTrue(accepted(expected))
            self.assertFalse(accepted("00" * 32))
            with ZipFile(archive, "a") as bundle:
                bundle.writestr("base/assets/additional.txt", "unsigned")
            self.assertFalse(accepted(expected))


if __name__ == "__main__":
    unittest.main()
