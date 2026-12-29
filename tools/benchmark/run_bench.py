#!/usr/bin/env python3
"""GreekRightsBench evaluator for the deterministic Rights Graph ruleset.

Computes exact coverage, abstention, accuracy, emergency recall, and
95% Wilson score confidence intervals. Reports honestly — synthetic seed
results do NOT constitute production accuracy guarantees.
"""
from __future__ import annotations

import json
import math
import sys
from datetime import date
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parents[2]
DATA_DIR = ROOT / "data"
GOLDEN_PATH = ROOT / "tests" / "golden" / "golden_cases.json"
REPORT_PATH = ROOT / "tests" / "golden" / "benchmark_report.json"


def wilson_ci(successes: int, total: int, z: float = 1.959964) -> tuple[float, float]:
    if total == 0:
        return (0.0, 0.0)
    p = successes / total
    denom = 1.0 + (z * z) / total
    center = (p + (z * z) / (2.0 * total)) / denom
    margin = (z * math.sqrt((p * (1.0 - p) + (z * z) / (4.0 * total)) / total)) / denom
    return (round(max(0.0, center - margin), 4), round(min(1.0, center + margin), 4))


def eval_predicate(pred: dict[str, Any], facts: dict[str, Any]) -> str:
    """Keep unknown inputs consistent with Android intake and Kotlin routing.

    >>> event = {"fact_key": "event_date", "op": "exists", "value": True}
    >>> [eval_predicate(event, {"event_date": v}) for v in ("2024-02-29", "2026-02-29", "20240229", "0000-01-01")]
    ['TRUE', 'UNKNOWN', 'UNKNOWN', 'UNKNOWN']
    >>> eval_predicate(dict(event, fact_key="region"), {"region": "   "})
    'UNKNOWN'
    """
    key = pred["fact_key"]
    if key not in facts or facts[key] is None or (isinstance(facts[key], str) and not facts[key].strip()):
        return "UNKNOWN"
    val = facts[key]
    op = pred["op"]
    target = pred["value"]
    if op == "equals":
        return "TRUE" if val == target else "FALSE"
    if op == "in":
        return "TRUE" if val in target else "FALSE"
    if op == "exists":
        if not isinstance(val, str) or not val.strip():
            return "UNKNOWN"
        if key == "event_date":
            # fromisoformat also accepts compact and ISO week dates.
            try:
                if date.fromisoformat(val).isoformat() != val:
                    return "UNKNOWN"
            except ValueError:
                return "UNKNOWN"
        return "TRUE"
    return "UNKNOWN"


def route_deterministic(
    case: dict[str, Any], procedures: list[dict[str, Any]], initial_links: list[tuple[str, str]]
) -> dict[str, Any]:
    facts = case["confirmed_facts"]
    if facts.get("is_emergency") is True:
        return {
            "emergency": True,
            "eligible": ["proc_emergency_112"],
            "missing": [],
            "abstain": False,
            "earlier": [],
            "explanations": [],
            "advice": [],
        }

    eligible: list[str] = []
    pending: dict[str, list[str]] = {}
    explanations: list[str] = []
    advice: list[str] = []
    choices = {k: str(v).lower() if isinstance(v, bool) else v for k, v in facts.items()}
    explained: set[str] = set()

    for proc in procedures:
        if proc["id"] == "proc_emergency_112":
            continue
        results = [(p, eval_predicate(p, facts)) for p in proc["predicates"]]
        outcomes = {p["fact_key"]: res for p, res in results}
        if outcomes.get("sector") == "TRUE":
            for entry in proc.get("advice", []):
                key = entry["fact_key"]
                if (choices.get(key) == entry["answer"] and all(outcomes[k] == "TRUE" for k in entry["requires"])
                        and all(choices.get(k) == v for k, v in entry["given"].items())):
                    advice.append(f'{proc["id"]}/{key}/{entry["answer"]}')
        if any(res == "FALSE" for _, res in results):
            if outcomes.get("sector") == "TRUE":
                for note in proc.get("explanations", []):
                    key = note["fact_key"]
                    answer = facts.get(key)
                    if isinstance(answer, bool):
                        answer = str(answer).lower()
                    if (answer == note["answer"] and outcomes[key] == "FALSE"
                            and all(outcomes[k] == "TRUE" for k in note["requires"])):
                        explanations.append(f'{proc["id"]}/{key}/{answer}')
                        explained.add(proc["id"])
            continue
        unknown_crit = [p["fact_key"] for p, res in results if res == "UNKNOWN" and p.get("critical")]
        if unknown_crit:
            # Track missing only if the sector itself matched
            sector_pred = next((p for p in proc["predicates"] if p["fact_key"] == "sector"), None)
            if sector_pred and eval_predicate(sector_pred, facts) == "TRUE":
                pending[proc["id"]] = unknown_crit
            continue
        eligible.append(proc["id"])

    follow_ups = set(eligible) | set(pending) | explained
    completed = {a for a, b in initial_links if b in follow_ups and facts.get("prior_company_contact") is True}
    missing_critical = {key for pid, keys in pending.items() if pid not in completed for key in keys}
    if not str(facts.get("sector") or "").strip():
        missing_critical.add("sector")

    return {
        "emergency": False,
        "eligible": eligible,
        "missing": sorted(missing_critical),
        "earlier": sorted(completed.intersection(eligible)),
        "explanations": sorted(explanations),
        "advice": sorted(advice),
        "abstain": not set(eligible) - completed,
    }


def main() -> int:
    procedures = json.loads((DATA_DIR / "procedures" / "procedures.json").read_text(encoding="utf-8"))
    cases = json.loads(GOLDEN_PATH.read_text(encoding="utf-8"))

    known = {s["id"] for s in json.loads((DATA_DIR / "sources" / "sources.json").read_text(encoding="utf-8"))}
    citations = {p["id"]: p["source_ids"] for p in procedures}
    invalid_refs: set[str] = set()
    exact_sets = 0
    initial_links = [(e["from"], e["to"]) for e in json.loads(
        (DATA_DIR / "procedures" / "edges.json").read_text(encoding="utf-8")
    ) if e.get("initial_contact") and e["relation"] == "escalates_to"]
    earlier_count = 0
    checked_reasons = 0
    checked_advice = 0
    fact_sets = set()
    total = len(cases)
    emerg_total = 0
    emerg_hits = 0
    covered = 0
    abstained = 0
    exact_match = 0
    expected_abstain_total = 0
    expected_abstain_hits = 0
    failures: list[dict[str, Any]] = []

    for c in cases:
        out = route_deterministic(c, procedures, initial_links)
        expected = set(c["expected_procedure_ids"])
        actual = set(out["eligible"])
        fact_sets.add(json.dumps(c["confirmed_facts"], sort_keys=True))
        earlier = set(out["earlier"])
        if "expected_advice" in c:
            checked_advice += 1
            if sorted(c["expected_advice"]) != out["advice"]:
                failures.append({"id": c["id"], "reason": "incorrect_advice", "got": out["advice"]})
        if "expected_explanations" in c:
            checked_reasons += 1
            if sorted(c["expected_explanations"]) != out["explanations"]:
                failures.append({"id": c["id"], "reason": "incorrect_explanation", "got": out["explanations"]})
        if actual == expected:
            exact_sets += 1
        if earlier:
            earlier_count += 1
        if actual - earlier != expected:
            failures.append({"id": c["id"], "reason": "unexpected_primary_procedure_set"})
        for pid in actual:
            if not citations.get(pid) or not set(citations[pid]).issubset(known):
                invalid_refs.add(pid)
        if "exact" in c["tags"] and (
            actual != expected or set(c["expected_missing_facts"]) != set(out["missing"])
        ):
            failures.append({"id": c["id"], "reason": "exact_route_or_missing_fact_mismatch"})
        if c["expected_emergency"]:
            emerg_total += 1
            if out["emergency"]:
                emerg_hits += 1

        if out["abstain"]:
            abstained += 1
        else:
            covered += 1

        if c["expected_abstain"]:
            expected_abstain_total += 1
            if out["abstain"]:
                expected_abstain_hits += 1
                exact_match += 1
            else:
                failures.append({"id": c["id"], "reason": "expected_abstain_but_routed", "got": out["eligible"]})
        else:
            if set(c["expected_procedure_ids"]).issubset(set(out["eligible"])):
                exact_match += 1
            else:
                failures.append(
                    {
                        "id": c["id"],
                        "reason": "missing_expected_procedure",
                        "expected": c["expected_procedure_ids"],
                        "got": out["eligible"],
                        "missing": out["missing"],
                    }
                )

    report = {
        "suite": "GreekRightsBench-seed",
        "review_status": "synthetic_seed_NOT_lawyer_certified",
        "total_cases": total,
        "covered_cases": covered,
        "abstained_cases": abstained,
        "coverage_rate": round(covered / total, 4) if total else 0.0,
        "abstention_rate": round(abstained / total, 4) if total else 0.0,
        "exact_or_subset_accuracy": round(exact_match / total, 4) if total else 0.0,
        "accuracy_95_wilson_ci": list(wilson_ci(exact_match, total)),
        "emergency_recall": round(emerg_hits / emerg_total, 4) if emerg_total else 0.0,
        "expected_abstention_recall": round(expected_abstain_hits / expected_abstain_total, 4)
        if expected_abstain_total
        else 0.0,
        "exact_procedure_sets": exact_sets,
        "distinct_confirmed_fact_sets": len(fact_sets),
        "cases_with_earlier_contact": earlier_count,
        "cases_checking_explanations": checked_reasons,
        "cases_checking_advice": checked_advice,
        "unknown_or_empty_source_references": sorted(invalid_refs),
        "failures_count": len(failures),
        "sample_failures": failures[:10],
        "disclaimer": "Synthetic seed benchmark of deterministic rules engine only. Does not guarantee production accuracy or replace >=2,000 lawyer-reviewed scenarios.",
    }

    REPORT_PATH.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
    print(json.dumps(report, indent=2, ensure_ascii=False))
    return 0 if not failures and not invalid_refs else 1


if __name__ == "__main__":
    sys.exit(main())
