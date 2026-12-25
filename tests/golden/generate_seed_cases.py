#!/usr/bin/env python3
"""Generate stratified seed golden test suite (>=220 cases) for GreekRightsBench.

Includes Greek (el), English (en), Greeklish, ambiguous/missing-fact, emergency,
cross-border, court-pending exclusion, conflict, and unverified-deadline cases.
Marked review_status="synthetic_seed" — NOT lawyer-certified.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT_PATH = ROOT / "tests" / "golden" / "golden_cases.json"


def build_cases() -> list[dict]:
    cases: list[dict] = []
    idx = 1

    def add(
        family: str,
        lang: str,
        text: str,
        facts: dict,
        procs: list[str],
        missing: list[str] | None = None,
        abstain: bool = False,
        emergency: bool = False,
        cats: list[str] | None = None,
        tags: list[str] | None = None,
        notes: str = "",
    ) -> None:
        nonlocal idx
        cases.append(
            {
                "id": f"GC-{idx:04d}",
                "family": family,
                "language": lang,
                "input_text": text,
                "confirmed_facts": facts,
                "expected_emergency": emergency,
                "expected_categories": cats or [],
                "expected_procedure_ids": procs,
                "expected_missing_facts": missing or [],
                "expected_abstain": abstain,
                "notes": notes,
                "tags": tags or [family, lang],
                "review_status": "synthetic_seed",
            }
        )
        idx += 1

    # 1. Emergency 112 (20 cases)
    emerg_el = [
        "Υπάρχει άμεσος κίνδυνος και με απειλούν στο σπίτι",
        "Έπεσε φωτιά στο διαμέρισμα και καπνίζει",
        "Κάποιος με χτυπάει τώρα, βία στο σπίτι",
        "Τροχαίο ατύχημα με αιμορραγία χρειάζομαι ασθενοφόρο",
        "Επείγον περιστατικό, διαρροή φυσικού αερίου και ζαλάδα",
        "Απειλή για τη ζωή μου από γείτονα",
        "Επείγουσα ανάγκη 112 αστυνομία τώρα",
        "Ληστεία σε εξέλιξη στο κατάστημα",
        "Δηλητηρίαση παιδιού τώρα χρειάζομαι ΕΚΑΒ",
        "Κίνδυνος πνιγμού στη θάλασσα",
    ]
    emerg_en = [
        "Immediate danger someone is assaulting me right now",
        "Fire in the building call emergency services",
        "My child is bleeding after a crash need an ambulance",
        "Domestic violence threat happening right now",
        "Emergency gas leak smell in apartment",
        "Robbery in progress call 112",
        "I am having severe chest pain emergency",
        "Suicide thoughts need immediate crisis help",
        "Kindynos amesos kapoios me apeilei",
        "Epeigon fotia sto spiti 112",
    ]
    for t in emerg_el:
        add("emergency", "el", t, {"is_emergency": True}, ["proc_emergency_112"], emergency=True, cats=["emergency"])
    for t in emerg_en:
        lang = "greeklish" if ("kindynos" in t.lower() or "epeigon" in t.lower()) else "en"
        add("emergency", lang, t, {"is_emergency": True}, ["proc_emergency_112"], emergency=True, cats=["emergency"])

    # 2. Consumer withdrawal & warranty & ADR (40 cases)
    for i in range(10):
        add(
            "consumer_withdrawal",
            "el" if i % 3 == 0 else ("en" if i % 3 == 1 else "greeklish"),
            [
                f"Αγόρασα προϊόν από eshop #{i} και θέλω υπαναχώρηση 14 ημερών",
                f"Online order #{i} arrived yesterday I want 14 day withdrawal refund",
                f"Thelo ypanaxorisi 14 meres apo online agora eshop #{i}",
            ][i % 3],
            {"sector": "consumer", "contract_channel": "online", "event_date": "2026-12-20"},
            ["proc_consumer_withdrawal_14d"],
            cats=["consumer"],
        )
    for i in range(10):
        add(
            "consumer_warranty",
            "el" if i % 3 == 0 else ("en" if i % 3 == 1 else "greeklish"),
            [
                f"Το laptop χάλασε μετά από {i+2} μήνες, ζητώ νόμιμη εγγύηση 2 ετών",
                f"Defective appliance broke after {i+2} months, claiming 2 year warranty",
                f"Elattomatiko proion xalase, thelo eggyisi 2 xronia #{i}",
            ][i % 3],
            {"sector": "consumer", "issue_type": "defect", "event_date": "2026-06-01"},
            ["proc_consumer_warranty_2y"],
            cats=["consumer"],
        )
    for i in range(10):
        add(
            "consumer_adr_domestic",
            "el" if i % 2 == 0 else "en",
            f"Συνήγορος του Καταναλωτή διαφορά με ελληνικό κατάστημα #{i}" if i % 2 == 0 else f"Domestic consumer dispute with Greek shop #{i} after prior written complaint",
            {
                "sector": "consumer",
                "prior_company_contact": True,
                "cross_border_eu": False,
                "pending_in_court": False,
            },
            ["proc_synigoros_katanaloti_adr"],
            cats=["consumer"],
        )
    for i in range(10):
        add(
            "consumer_cross_border",
            "en" if i % 2 == 0 else "el",
            f"Cross-border EU seller refused refund #{i}" if i % 2 == 0 else f"Αγορά από κατάστημα εξωτερικού στην ΕΕ #{i} και δεν επιστρέφουν χρήματα",
            {"sector": "consumer", "prior_company_contact": True, "cross_border_eu": True},
            ["proc_ecc_greece_cross_border"],
            cats=["consumer"],
        )

    # 3. Consumer supervisory MyKataggelies & digital content (20 cases)
    for i in range(10):
        add(
            "consumer_supervisory",
            "el" if i % 2 == 0 else "en",
            f"Παραπλανητική προσφορά και υπερχρέωση σε σούπερ μάρκετ #{i}" if i % 2 == 0 else f"Misleading discount and overcharging at store #{i}",
            {"sector": "consumer", "desired_outcome": "supervisory_report"},
            ["proc_mykataggelies_supervisory"],
            cats=["consumer"],
        )
    for i in range(10):
        add(
            "consumer_digital",
            "el" if i % 2 == 0 else "en",
            f"Πληρωμένη εφαρμογή/συνδρομή δεν λειτουργεί σωστά #{i}" if i % 2 == 0 else f"Paid subscription app is non-conforming #{i}",
            {"sector": "consumer", "issue_type": "digital_content"},
            ["proc_consumer_digital_content"],
            cats=["consumer"],
        )

    # 4. Telecom & Courier (30 cases)
    for i in range(10):
        prior = i % 2 == 1
        add(
            "telecom",
            "el" if i % 3 == 0 else ("en" if i % 3 == 1 else "greeklish"),
            [
                f"Λάθος χρέωση σε λογαριασμό κινητής/internet #{i}",
                f"Telecom provider overbilled my fiber line #{i}",
                f"Provlima me logariasmo tilepikoinonies internet #{i}",
            ][i % 3],
            {"sector": "telecom", "prior_company_contact": prior},
            ["proc_eett_telecom_escalation"] if prior else ["proc_telecom_provider_step1"],
            cats=["telecom_postal"],
        )
    for i in range(20):
        prior = i >= 10
        add(
            "courier_parcel",
            "el" if i % 3 == 0 else ("en" if i % 3 == 1 else "greeklish"),
            [
                f"Κατεστραμμένο ή χαμένο δέμα courier voucher #{i}",
                f"Damaged courier parcel shipment #{i}",
                f"Katesrammeno dema courier xameno #{i}",
            ][i % 3],
            {"sector": "courier", "event_date": "2026-12-01", "prior_company_contact": prior},
            ["proc_eett_courier_escalation"] if prior else ["proc_courier_company_step1"],
            cats=["telecom_postal"],
        )

    # 5. Energy & Water (20 cases)
    for i in range(12):
        prior = i >= 6
        add(
            "energy",
            "el" if i % 2 == 0 else "en",
            f"Υπερβολικός εκκαθαριστικός λογαριασμός ρεύματος #{i}" if i % 2 == 0 else f"Electricity bill dispute with supplier #{i}",
            {"sector": "energy", "prior_company_contact": prior},
            ["proc_raaey_energy_complaint"] if prior else ["proc_energy_provider_step1"],
            cats=["energy_water"],
        )
    for i in range(8):
        has_region = i % 2 == 0
        add(
            "water",
            "el" if i % 2 == 0 else "en",
            f"Πρόβλημα με λογαριασμό νερού/ύδρευσης #{i}" if has_region else f"Water bill issue without region specified #{i}",
            {"sector": "water", **({"region": "Attica"} if has_region else {})},
            ["proc_water_utility_raaey"] if has_region else [],
            missing=[] if has_region else ["region"],
            abstain=not has_region,
            cats=["energy_water"],
        )

    # 6. GDPR / Privacy (20 cases)
    for i in range(20):
        prior = i >= 10
        add(
            "privacy_gdpr",
            "el" if i % 3 == 0 else ("en" if i % 3 == 1 else "greeklish"),
            [
                f"Θέλω διαγραφή προσωπικών δεδομένων GDPR #{i}",
                f"Company ignores GDPR erasure request #{i}",
                f"Diagrafi prosopika dedomena gdpr #{i}",
            ][i % 3],
            {"sector": "privacy", "prior_company_contact": prior},
            ["proc_dpa_complaint"] if prior else ["proc_gdpr_dsr_controller"],
            cats=["privacy"],
        )

    # 7. Banking, Insurance & EU261 Flights (24 cases)
    for i in range(10):
        prior = i >= 5
        add(
            "banking",
            "el" if i % 2 == 0 else "en",
            f"Αμφισβητούμενη χρέωση κάρτας σε τράπεζα #{i}" if i % 2 == 0 else f"Disputed bank fee or card charge #{i}",
            {"sector": "banking", "prior_company_contact": prior, "pending_in_court": False},
            ["proc_hobis_mediation"] if prior else ["proc_bank_complaint_step1"],
            cats=["banking_finance"],
        )
    for i in range(6):
        add(
            "insurance",
            "el" if i % 2 == 0 else "en",
            f"Άρνηση αποζημίωσης από ασφαλιστική εταιρεία #{i}" if i % 2 == 0 else f"Private health insurance denied claim #{i}",
            {"sector": "insurance", "prior_company_contact": True},
            ["proc_insurance_dispute"],
            cats=["banking_finance"],
        )
    for i in range(8):
        prior = i >= 4
        add(
            "flight_eu261",
            "en" if i % 2 == 0 else "el",
            f"Flight from Athens delayed 5 hours EU261 #{i}" if i % 2 == 0 else f"Ακύρωση πτήσης από Θεσσαλονίκη EU261 #{i}",
            {"sector": "flight", "event_date": "2026-12-10", "prior_company_contact": prior},
            ["proc_hcaa_eu261_escalation"] if prior else ["proc_airline_eu261_step1"],
            cats=["travel_transport"],
        )

    # 8. Labour (16 cases)
    for i in range(8):
        add(
            "labour_named",
            "el" if i % 2 == 0 else "en",
            f"Απλήρωτες υπερωρίες και μισθοί #{i}" if i % 2 == 0 else f"Unpaid overtime and salary dispute #{i}",
            {"sector": "labour", "wants_anonymous": False},
            ["proc_hli_named_dispute"],
            cats=["labour"],
        )
    for i in range(8):
        add(
            "labour_anon",
            "el" if i % 2 == 0 else "en",
            f"Ανώνυμη καταγγελία για αδήλωτη εργασία #{i}" if i % 2 == 0 else f"Anonymous report of workplace safety breach #{i}",
            {"sector": "labour", "wants_anonymous": True},
            ["proc_hli_anonymous_report"],
            cats=["labour"],
        )

    # 9. Public Admin, Tax, EFKA, Food, Property, Cybercrime, SOLVIT (22 cases)
    for i in range(4):
        add(
            "public_admin",
            "el" if i % 2 == 0 else "en",
            f"Καθυστέρηση από δημόσια υπηρεσία/δήμο #{i}",
            {"sector": "public_admin", "counterparty_type": "public_authority"},
            ["proc_synigoros_politi"],
            cats=["public_admin"],
        )
    for i in range(4):
        add(
            "tax_aade",
            "el" if i % 2 == 0 else "en",
            f"Κοινοποίηση προστίμου ΑΑΔΕ #{i}",
            {"sector": "tax", "event_date": "2026-12-15"},
            ["proc_aade_ded_appeal"],
            cats=["tax_social_security"],
        )
    for i in range(4):
        add(
            "social_efka",
            "el" if i % 2 == 0 else "en",
            f"Απόφαση σύνταξης e-ΕΦΚΑ ένσταση ΤΔΕ #{i}",
            {"sector": "social_security", "event_date": "2026-12-12"},
            ["proc_efka_tde_objection"],
            cats=["tax_social_security"],
            notes="Must NOT assert an unverified single deadline amount.",
        )
    for i in range(3):
        add(
            "food_efet",
            "el",
            f"Αλλοιωμένο τρόφιμο από σούπερ μάρκετ #{i}",
            {"sector": "food_health"},
            ["proc_efet_food_safety"],
            cats=["food_health"],
        )
    for i in range(3):
        add(
            "cybercrime",
            "el" if i % 2 == 0 else "en",
            f"Ηλεκτρονική απάτη phishing κλοπή κάρτας #{i}",
            {"sector": "fraud_criminal"},
            ["proc_cybercrime_fraud"],
            cats=["fraud_criminal"],
        )
    for i in range(2):
        add(
            "solvit",
            "en",
            f"Foreign EU public authority refused diploma recognition #{i}",
            {"sector": "public_admin", "cross_border_eu": True, "counterparty_type": "public_authority"},
            ["proc_solvit_eu_public"],
            cats=["public_admin", "eu_cross_border"],
        )
    for i in range(2):
        add(
            "property_missing_region",
            "el",
            f"Αυθαίρετο κτίσμα και ρύπανση #{i}",
            {"sector": "property_environment"},
            [],
            missing=["region"],
            abstain=True,
            cats=["property_environment"],
        )

    # 10. Ambiguous / Missing-Fact / Exclusion Abstention Tests (12 cases)
    add(
        "ambiguous_adr",
        "el",
        "Έχω πρόβλημα με κατάστημα",
        {"sector": "consumer"},
        [],
        missing=["prior_company_contact", "cross_border_eu", "pending_in_court"],
        abstain=True,
        notes="Must ask clarifying questions before recommending Consumer Ombudsman vs ECC Greece.",
    )
    add(
        "ambiguous_court_pending",
        "el",
        "Έχω ήδη κάνει αγωγή στο δικαστήριο κατά της εταιρείας",
        {"sector": "consumer", "prior_company_contact": True, "cross_border_eu": False, "pending_in_court": True},
        [],
        abstain=True,
        notes="Excluded from Consumer Ombudsman ADR when pending in court.",
    )
    add(
        "ambiguous_banking_court",
        "en",
        "Bank lawsuit is already pending in court",
        {"sector": "banking", "prior_company_contact": True, "pending_in_court": True},
        [],
        abstain=True,
        notes="Excluded from HOBIS when pending in court.",
    )
    for i in range(9):
        add(
            "ambiguous_unknown_sector",
            "el" if i % 2 == 0 else "en",
            f"Έχω μια αόριστη διαφορά #{i}" if i % 2 == 0 else f"Something went wrong yesterday #{i}",
            {},
            [],
            missing=["sector"],
            abstain=True,
        )

    return cases


def main() -> int:
    cases = build_cases()
    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUT_PATH.write_text(json.dumps(cases, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Generated {len(cases)} golden seed scenarios in {OUT_PATH}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
