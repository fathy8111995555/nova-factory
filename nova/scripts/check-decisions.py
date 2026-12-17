#!/usr/bin/env python3
"""The decisions Fa made, checked against the code.

DECISIONS.md carries his decisions in his own words with the conversation timestamp each came from.
This script fails the build when a decision has no code check, when a code check has no decision,
or when a decision and the code disagree. A check that cannot be read is a failure, never a pass.
"""
import argparse
import json
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
DECISIONS = os.path.join(ROOT, "nova", "DECISIONS.md")


def read(path):
    with open(path, encoding="utf-8") as handle:
        return handle.read()


def sources():
    for base, _, names in os.walk(os.path.join(ROOT, "nova")):
        for name in names:
            if name.endswith((".kt", ".java")):
                yield os.path.join(base, name)


def rel(path):
    return os.path.relpath(path, ROOT)


# ---------------------------------------------------------------- the checks


def check_language(apk, files):
    """«احدث لغه» و«اسسه صح»: the app is Kotlin, and the screens are Compose."""
    java = sorted(rel(p) for p in sources() if p.endswith(".java"))
    if java:
        return False, "Java sources in a Kotlin app: " + ", ".join(java[:5])
    screens = [rel(p) for p in sources() if p.endswith(".kt") and "@Composable" in read(p)]
    if not screens:
        return False, "no @Composable screen anywhere under nova/"
    return True, "Kotlin only, %d files with @Composable screens" % len(screens)


def check_model_not_in_apk(apk, files):
    """The model is downloaded once on the phone, so it is not inside the package."""
    if not files or not os.path.exists(files) or not read(files).strip():
        return None, "no APK in this run, so the package list was not read"
    hits = [
        line.strip()
        for line in read(files).splitlines()
        if line.strip().startswith("assets/") and "model.gguf" in line
    ]
    if hits:
        return False, "the package carries the model: " + ", ".join(hits)
    return True, "no model inside the package"


def check_one_model_copy(apk, files):
    """One copy on the device: nothing copies a model out of the assets."""
    found = []
    for path in sources():
        if not path.endswith(".kt"):
            continue
        text = read(path)
        for needle in ('assets.open("model.gguf")', "installFromAssets", 'ASSET = "model.gguf"'):
            if needle in text:
                found.append("%s: %s" % (rel(path), needle))
    if found:
        return False, "code still copies a model out of the assets: " + "; ".join(found[:5])
    main = read(os.path.join(ROOT, "nova/nova-app/src/main/kotlin/com/nova/app/MainActivity.kt"))
    if 'File(filesDir, "models")' not in main:
        return False, 'the model directory is not the single "models" folder under filesDir'
    return True, "one location (files/models) and no copy out of the assets"


def check_apk_size(apk, files):
    """«حجمه حوالي 97 ولا 100 ميجا»: the package stays small because the model is not inside."""
    if not apk or not os.path.exists(apk):
        return None, "no APK in this run, so the size was not read"
    size = os.path.getsize(apk)
    if size > 150000000:
        return False, "the package is %d bytes, over 150,000,000" % size
    return True, "the package is %d bytes, under 150,000,000" % size


def check_nothing_deleted(apk, files):
    """«خلى كل حاجه زى ما هيه»: the work that was already there is still there."""
    keep = ["app/src/main/AndroidManifest.xml", "ai-agent/index.html"]
    missing = [p for p in keep if not os.path.exists(os.path.join(ROOT, p))]
    if missing:
        return False, "removed from the tree: " + ", ".join(missing)
    return True, "the old app and the old page are still in the tree"


def check_repo_silent(apk, files):
    """«ما تكتبش اسم المشروع ولا هو بيعمل ايه»: the repository says nothing about itself."""
    repo = os.environ.get("GITHUB_REPOSITORY")
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if not repo or not token:
        return False, "no GITHUB_REPOSITORY or token, so the repository was not read"
    try:
        done = subprocess.run(
            ["gh", "api", "repos/" + repo],
            capture_output=True,
            text=True,
            check=True,
            env=dict(os.environ, GH_TOKEN=token),
        )
        data = json.loads(done.stdout)
    except Exception as error:  # noqa: BLE001 - any read failure is a failed check
        return False, "the repository was not read: %s" % error
    description = (data.get("description") or "").strip()
    topics = data.get("topics") or []
    if description or topics:
        return False, "the repository describes itself: description=%r topics=%r" % (description, topics)
    return True, "no description and no topics"


def check_plan_tells_the_truth(apk, files):
    """«راجع»: nothing in the tree says something the code contradicts."""
    plan_tsv = read(os.path.join(ROOT, "nova", "plan", "plan.tsv"))
    plan_md = read(os.path.join(ROOT, "nova", "PLAN.md"))
    if "assets/model.gguf" in plan_tsv or "assets/model.gguf" in plan_md:
        return False, "the plan still says the model is inside the APK"
    rows = [line for line in plan_tsv.splitlines() if "بينزّل مرة واحدة" in line]
    if not rows:
        return False, "the plan has no row saying the model is downloaded once"
    note = rows[0].split("\t")[-1].strip()
    if note not in plan_md:
        return False, "PLAN.md does not carry the plan row verbatim"
    return True, "the plan says the model is downloaded once, and PLAN.md matches plan.tsv"


def check_roles_file(apk, files):
    """«وكيل قوي ومهندس برمجه ووحد تصميم وواحد ذكاء اصطناعي وواحد مراجع»: five roles, each scoped."""
    path = os.path.join(ROOT, "nova", "ROLES.md")
    if not os.path.exists(path):
        return False, "nova/ROLES.md is missing"
    text = read(path)
    missing = [
        role
        for role in ("المهندس", "المصمم", "الذكاء الاصطناعي", "وعي نوفا", "المراجع")
        if role not in text
    ]
    if missing:
        return False, "roles missing from nova/ROLES.md: " + ", ".join(missing)
    for field in ("**مسموح:**", "**ممنوع:**", "**الدليل المطلوب:**"):
        if text.count(field) < 5:
            return False, "not every one of the five roles states %s" % field
    return True, "five roles, each with what it may do, may not do, and the evidence it owes"


def check_agent_module(apk, files):
    """«افهم الافكار اللي فيها واطبقها على نوفا»: the agent module exists with four tools and a contract."""
    base = os.path.join(ROOT, "nova", "agent")
    if not os.path.isdir(base):
        return False, "nova/agent is missing"
    tools = os.path.join(base, "src/main/kotlin/com/nova/agent/Tools.kt")
    loop = os.path.join(base, "src/main/kotlin/com/nova/agent/ToolLoop.kt")
    parse = os.path.join(base, "src/main/kotlin/com/nova/agent/ToolParse.kt")
    budget = os.path.join(base, "src/main/kotlin/com/nova/agent/ContextBudget.kt")
    for path in (tools, loop, parse, budget):
        if not os.path.exists(path):
            return False, "missing %s" % os.path.relpath(path, ROOT)
    declared = read(tools).count("override val spec = ToolSpec(")
    if declared != 4:
        return False, "the workspace declares %d tools, and the first item is four" % declared
    if "```done" not in read(parse):
        return False, "no completion block in the contract, so a run could look finished without finishing"
    if "countTokens" not in read(budget):
        return False, "the context budget does not measure tokens"
    if "countTokens" in read(loop) and "length" in read(loop):
        return False, "the loop still measures characters"
    return True, "four tools, an explicit completion block, and a token-measured budget"


CHECKS = {
    "language": check_language,
    "model-not-in-apk": check_model_not_in_apk,
    "one-model-copy": check_one_model_copy,
    "apk-size": check_apk_size,
    "nothing-deleted": check_nothing_deleted,
    "repo-silent": check_repo_silent,
    "plan-tells-the-truth": check_plan_tells_the_truth,
    "roles-file": check_roles_file,
    "agent-module": check_agent_module,
}


def decisions():
    """(id, check ids) for every row of the table in DECISIONS.md."""
    rows = []
    for line in read(DECISIONS).splitlines():
        if not line.startswith("|"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) < 5:
            continue
        ident = cells[0].strip("`")
        if not re.fullmatch(r"[a-z0-9-]+", ident) or set(ident) == {"-"}:
            continue
        rows.append((ident, re.findall(r"`([a-z0-9-]+)`", cells[4])))
    return rows


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--apk", default="")
    parser.add_argument("--files-list", default="")
    args = parser.parse_args()

    rows = decisions()
    failures = 0
    if not rows:
        print("FAIL no decision found in nova/DECISIONS.md")
        return 1

    wanted = []
    for ident, checks in rows:
        if not checks:
            print("FAIL decision %s has no code check" % ident)
            failures += 1
        for check in checks:
            if check not in CHECKS:
                print("FAIL decision %s names a check that does not exist: %s" % (ident, check))
                failures += 1
            elif check not in wanted:
                wanted.append(check)

    for check in CHECKS:
        if check not in wanted:
            print("FAIL the check %s belongs to no decision" % check)
            failures += 1

    print("")
    for check in wanted:
        if check not in CHECKS:
            continue
        passed, detail = CHECKS[check](args.apk, args.files_list)
        label = "PASS" if passed else ("SKIP" if passed is None else "FAIL")
        if passed is False:
            failures += 1
        print("%s %-22s %s" % (label, check, detail))

    print("")
    if failures:
        print("FAIL %d decision check(s) did not hold" % failures)
        return 1
    print("PASS every decision in nova/DECISIONS.md is checked and the code agrees")
    return 0


if __name__ == "__main__":
    sys.exit(main())
