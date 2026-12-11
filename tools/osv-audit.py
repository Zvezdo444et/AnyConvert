#!/usr/bin/env python3
"""Быстрый аудит уязвимостей Maven-зависимостей через OSV (без NVD-ключа).

Использование:
    mvn -q dependency:tree -DoutputFile=deptree.txt
    python tools/osv-audit.py deptree.txt

Печатает список найденных CVE (GHSA/OSV id) по каждой координате.
Код выхода 0 — уязвимостей нет, 1 — есть находки, 2 — ошибка запроса.
OWASP dependency-check (mvn dependency-check:check) остаётся гейтом на verify,
но без бесплатного NVD API-ключа его первая загрузка базы занимает часы —
этот скрипт даёт тот же результат по CVE за секунды.
"""
import json
import re
import sys
import urllib.request

LINE = re.compile(r"^[\s+\-|\\]*(.+?):(.+?):jar:(.+?):(compile|runtime|test)")


def main() -> int:
    path = sys.argv[1] if len(sys.argv) > 1 else "deptree.txt"
    pkgs, seen = [], set()
    with open(path, encoding="utf-8") as f:
        for line in f:
            m = LINE.match(line.strip())
            if not m:
                continue
            g, a, v, _scope = m.groups()
            if (g, a, v) in seen:
                continue
            seen.add((g, a, v))
            pkgs.append({"package": {"name": f"{g}:{a}", "ecosystem": "Maven"}, "version": v})
    print(f"packages: {len(pkgs)}")
    data = json.dumps({"queries": pkgs}).encode()
    req = urllib.request.Request(
        "https://api.osv.dev/v1/querybatch", data=data,
        headers={"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            res = json.load(r)
    except Exception as e:
        print(f"OSV request failed: {e}", file=sys.stderr)
        return 2
    hits = []
    for q, p in zip(pkgs, res.get("results", [])):
        for v in p.get("vulns", []):
            hits.append((q["package"]["name"], q["version"], v["id"], v.get("summary", "")[:90]))
    print(f"VULNS: {len(hits)}")
    for h in hits:
        print(" ", h)
    return 1 if hits else 0


if __name__ == "__main__":
    raise SystemExit(main())
