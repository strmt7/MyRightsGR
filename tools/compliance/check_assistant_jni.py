"""Check the method definitions in the minified APK that LiteRT looks up via JNI."""

from collections.abc import Iterable
import sys


# apkanalyzer dex packages --defined-only reports Java names and parameter types.
# Checking classes or method names alone would accept unrelated overloads.
REQUIRED = {
    "SamplerConfig int getTopK()",
    "SamplerConfig double getTopP()",
    "SamplerConfig double getTemperature()",
    "SamplerConfig int getSeed()",
    "ThinkingConfig boolean getEnableThinking()",
    "ThinkingConfig int getThinkingTokenBudget()",
    "Conversation$JniMessageCallbackImpl void onMessage(java.lang.String)",
    "Conversation$JniMessageCallbackImpl void onDone(java.lang.String)",
    "Conversation$JniMessageCallbackImpl void onError(int,java.lang.String)",
}


def verify(lines: Iterable[str]) -> None:
    missing = REQUIRED.copy()
    for line in lines:
        fields = line.split(maxsplit=5)
        if len(fields) == 6 and fields[:2] == ["M", "d"]:
            prefix = "com.google.ai.edge.litertlm."
            if fields[5].startswith(prefix):
                missing.discard(fields[5][len(prefix):].strip())
    if missing:
        raise SystemExit("Missing native callback or configuration method: " + ", ".join(sorted(missing)))


if __name__ == "__main__":
    verify(sys.stdin)
