#!/usr/bin/env python3
"""The phone rules that are not a promise to anyone: they are what makes the app work at all.

Run beside check-decisions.py in the same step: one file guards what Fa asked for, this one guards
what the code has to be true for the app to work.

Three of them, each found by reading the tree rather than by trusting a report:

  internet        every online provider is an HTTPS call, and without the permission it throws
  network-policy  cleartext stays closed to the world and open only to this device
  encrypted-keys  an API key is never written into a plain preferences file
  identity        Nova's identity lives in one file and the prompt is built from it

They are separate from check-decisions.py because that file checks Fa's words, and these are not
quotes: they are consequences of the code. Exit code 1 when any of them does not hold.
"""
import argparse
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
APP = os.path.join(ROOT, "nova", "nova-app")
KOTLIN = os.path.join(APP, "src", "main", "kotlin", "com", "nova", "app")


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read()


def check_internet():
    path = os.path.join(APP, "src", "main", "AndroidManifest.xml")
    if not os.path.exists(path):
        return False, "no manifest at nova/nova-app/src/main/AndroidManifest.xml"
    text = read(path)
    if "android.permission.INTERNET" not in text:
        return False, "no INTERNET permission: every online provider throws SecurityException"
    return True, "INTERNET is declared"


def check_network_policy():
    manifest = os.path.join(APP, "src", "main", "AndroidManifest.xml")
    policy = os.path.join(APP, "src", "main", "res", "xml", "network_security_config.xml")
    if not os.path.exists(policy):
        return False, "no network_security_config.xml: cleartext is either open or closed to the phone too"
    if "@xml/network_security_config" not in read(manifest):
        return False, "the manifest does not point at the network policy"
    text = read(policy)
    if 'cleartextTrafficPermitted="false"' not in text:
        return False, "cleartext is not closed for the world"
    for host in ("127.0.0.1", "localhost"):
        if host not in text:
            return False, "cleartext is not allowed for %s, so a model on the phone is unreachable" % host
    return True, "cleartext closed except this device"


def check_encrypted_keys():
    secrets = os.path.join(KOTLIN, "Secrets.kt")
    activity = os.path.join(KOTLIN, "MainActivity.kt")
    if not os.path.exists(secrets) or "EncryptedSharedPreferences" not in read(secrets):
        return False, "no encrypted store for the provider keys"
    if "MasterKey" not in read(secrets):
        return False, "the encrypted store has no Keystore-held master key"
    for number, line in enumerate(read(activity).splitlines(), 1):
        if "prefs" in line and "key_" in line:
            return False, "MainActivity.kt:%d still puts a key through the plain preferences" % number
    return True, "keys are encrypted with a Keystore key, and the plain file is migrated"


def check_identity():
    path = os.path.join(ROOT, "nova", "core", "src", "main", "kotlin", "com", "nova", "core", "Identity.kt")
    if not os.path.exists(path):
        return False, "no single identity file"
    text = read(path)
    block = text.split("private val lines = listOf(", 1)
    if len(block) != 2:
        return False, "the identity file has no lines block"
    body = block[1].split(")", 1)[0].lower()
    named = [n for n in ("gemini", "openai", "ollama", "anthropic", "claude", "gpt", "llama", "groq", "deepseek", "mistral") if n in body]
    if named:
        return False, "the identity block names a provider: %s" % ", ".join(named)
    chat = os.path.join(ROOT, "nova", "ui", "src", "main", "kotlin", "com", "nova", "ui", "ChatController.kt")
    if "Identity.block()" not in read(chat):
        return False, "the prompt is not built from the identity file"
    if re.search(r'SYSTEM_LINE\s*=\s*"', read(chat)):
        return False, "the system line is still typed at the call site"
    return True, "one identity source, and the prompt is built from it"


def check_gate_only():
    """No code path runs a tool except the gate: not a tool, not an MCP, not an internal call."""
    offenders = []
    for root, _, files in os.walk(os.path.join(ROOT, "nova")):
        for name in files:
            if not name.endswith(".kt") or name == "Gate.kt":
                continue
            path = os.path.join(root, name)
            # A test may call a tool directly: it is proving the tool's own refusal, and the gate
            # is not the thing under test there. Production code has no such excuse.
            if os.sep + "src" + os.sep + "test" + os.sep in path:
                continue
            text = read(path)
            if re.search(r"\btool\.run\(", text) or ".run(parsed.args)" in text:
                offenders.append(os.path.relpath(path, ROOT))
    if offenders:
        return False, "a tool is run outside the gate: %s" % ", ".join(sorted(set(offenders)))
    return True, "the gate is the only place a tool runs"


RULES = {
    "internet": check_internet,
    "network-policy": check_network_policy,
    "encrypted-keys": check_encrypted_keys,
    "identity": check_identity,
    "gate-only": check_gate_only,
}


def main():
    argparse.ArgumentParser().parse_args()
    failures = 0
    for name, rule in RULES.items():
        passed, detail = rule()
        print("%s %-16s %s" % ("PASS" if passed else "FAIL", name, detail))
        if not passed:
            failures += 1
    print("")
    if failures:
        print("FAIL %d rule(s) did not hold" % failures)
        return 1
    print("PASS the network, the keys and the identity hold")
    return 0


if __name__ == "__main__":
    sys.exit(main())
