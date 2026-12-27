"""Convert actionlint JSON diagnostics to SARIF without uploading source snippets."""
import json
from pathlib import Path
import sys


def report(diagnostics):
    results = []
    for item in diagnostics:
        path = Path(item["filepath"]).resolve().relative_to(Path.cwd().resolve())
        if path.parent.as_posix() != ".github/workflows" or path.suffix not in (".yml", ".yaml"):
            raise ValueError("Expected a workflow diagnostic")
        results.append({
            "ruleId": item["kind"],
            "level": "error",
            "message": {"text": item["message"]},
            "locations": [{"physicalLocation": {
                "artifactLocation": {"uri": path.as_posix()},
                "region": {"startLine": max(1, item["line"]), "startColumn": max(1, item["column"])},
            }}],
        })
    return {
        "version": "2.1.0",
        "runs": [{
            "tool": {"driver": {"name": "actionlint", "rules": [
                {"id": rule} for rule in sorted({r["ruleId"] for r in results})
            ]}},
            "results": results,
        }],
    }


if __name__ == "__main__":
    json.dump(report(json.load(sys.stdin)), sys.stdout)
