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

    # Confirm these facts explicitly. A complaint description does not establish them.
    shopping = dict(sector="consumer", counterparty_type="private_business", personal_purchase=True)
    dispute = dict(**shopping, prior_company_contact=True, unresolved=True)
    domestic = dict(**dispute, seller_location="gr", lawful_receipt=True, court_filed=False, consumer_year_passed=False)
    cross_border = dict(**dispute, seller_location="other_eu", resident_gr=True, purchase_proof=True, pending_in_court=False)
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
            {**shopping, "contract_channel": "online", "event_date": "2026-12-20"},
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
            {**shopping, "issue_type": "defect", "event_date": "2026-06-01"},
            ["proc_consumer_warranty_2y"],
            cats=["consumer"],
        )
    for i in range(10):
        add(
            "consumer_adr_domestic",
            "el" if i % 2 == 0 else "en",
            f"Συνήγορος του Καταναλωτή διαφορά με ελληνικό κατάστημα #{i}" if i % 2 == 0 else f"Domestic consumer dispute with Greek shop #{i} after prior written complaint",
            domestic.copy(),
            ["proc_synigoros_katanaloti_adr"],
            cats=["consumer"],
        )
    for i in range(10):
        add(
            "consumer_cross_border",
            "en" if i % 2 == 0 else "el",
            f"Cross-border EU seller refused refund #{i}" if i % 2 == 0 else f"Αγορά από κατάστημα εξωτερικού στην ΕΕ #{i} και δεν επιστρέφουν χρήματα",
            cross_border.copy(),
            ["proc_ecc_greece_cross_border"],
            cats=["consumer"],
        )

    # 3. Consumer supervisory MyKataggelies & digital content (20 cases)
    for i in range(10):
        add(
            "consumer_supervisory",
            "el" if i % 2 == 0 else "en",
            f"Παραπλανητική προσφορά και υπερχρέωση σε σούπερ μάρκετ #{i}" if i % 2 == 0 else f"Misleading discount and overcharging at store #{i}",
            {**shopping, "desired_outcome": "supervisory_report"},
            ["proc_mykataggelies_supervisory"],
            cats=["consumer"],
        )
    for i in range(10):
        add(
            "consumer_digital",
            "el" if i % 2 == 0 else "en",
            f"Πληρωμένη εφαρμογή/συνδρομή δεν λειτουργεί σωστά #{i}" if i % 2 == 0 else f"Paid subscription app is non-conforming #{i}",
            {**shopping, "issue_type": "digital_content"},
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
            {"sector": "telecom", "prior_company_contact": prior,
             **({"eett_unresolved": True, "telecom_reference": True} if prior else {})},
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
            {"sector": "courier", "event_date": "2026-12-01", "prior_company_contact": prior,
             **({"eett_unresolved": True, "postal_in_time": True, "postal_committee": True} if prior else {})},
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
            {"sector": "energy", "prior_company_contact": prior, **({"energy_on_portal": i >= 8} if prior else {})},
            ["proc_raaey_energy_complaint"] if i >= 8 else ([] if prior else ["proc_energy_provider_step1"]),
            abstain=prior and i < 8,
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
                f"I want my data erased under the GDPR #{i}",
                f"Diagrafi prosopika dedomena gdpr #{i}",
            ][i % 3],
            {"sector": "privacy", "privacy_issue": "rights", "prior_company_contact": prior,
             **({"privacy_reply": "late" if i >= 15 else "waiting"} if prior else {})},
            ["proc_dpa_complaint"] if i >= 15 else ([] if prior else ["proc_gdpr_dsr_controller"]),
            abstain=prior and i < 15,
            cats=["privacy"],
        )

    # 7. Banking, Insurance & EU261 Flights (24 cases)
    bank = dict(sector="banking", bank_request="complaint", prior_company_contact=False)
    mediation = dict(bank, prior_company_contact=True, finance_unresolved=True, bank_applicant=True,
                     bank_in_time=True, participating_provider=True, financial_proceedings=False, bank_dispute="other")
    insured = dict(sector="insurance", insurance_role=True, prior_company_contact=True, finance_unresolved=True)
    settlement = dict(insured, insurance_goal="mediation", insurance_private=True, insurer_in_gr=True,
                      court_filed=False, insurance_receipt=True, insurance_in_time=True)
    supervision = dict(insured, insurance_goal="review", insurance_reply="late")
    request = dict(sector="banking", bank_request="statement", borrower_role=True, statement_provided=False)
    for i in range(10):
        prior = i >= 5
        add(
            "banking",
            "el" if i % 2 == 0 else "en",
            f"Αμφισβητούμενη χρέωση κάρτας σε τράπεζα #{i}" if i % 2 == 0 else f"Disputed bank fee or card charge #{i}",
            (mediation if prior else bank).copy(),
            ["proc_hobis_mediation"] if prior else ["proc_bank_complaint_step1"],
            cats=["banking_finance"],
        )
    for i in range(6):
        add(
            "insurance",
            "el" if i % 2 == 0 else "en",
            f"Άρνηση αποζημίωσης από ασφαλιστική εταιρεία #{i}" if i % 2 == 0 else f"Private health insurance denied claim #{i}",
            settlement.copy(),
            ["proc_insurance_dispute"],
            cats=["banking_finance"],
        )
    for i in range(8):
        prior = i >= 4
        add(
            "flight_eu261",
            "en" if i % 2 == 0 else "el",
            f"Flight from Athens delayed 5 hours EU261 #{i}" if i % 2 == 0 else f"Ακύρωση πτήσης από Θεσσαλονίκη EU261 #{i}",
            {"sector": "flight", "event_date": "2026-12-10", "prior_company_contact": prior,
             "flight_route": "gr", "flight_issue": "delay" if i % 2 == 0 else "cancel",
             **({"flight_reply": "dispute" if i < 6 else "unanswered"} if prior else {})},
            ["proc_hcaa_eu261_escalation"] if prior else ["proc_airline_eu261_step1"],
            cats=["travel_transport"],
        )

    # 8. Labour
    for i in range(8):
        add(
            "labour_named",
            "el" if i % 2 == 0 else "en",
            f"Απλήρωτες υπερωρίες και μισθοί #{i}" if i % 2 == 0 else f"Unpaid overtime and salary dispute #{i}",
            {"sector": "labour", "wants_anonymous": False, "labour_goal": "dispute"},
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
            [],
            missing=["public_scope", "public_issue", "public_proceedings", "public_contact",
                     "omb_age", "desired_outcome", "mobbing_stage"],
            abstain=True,
            notes="Legacy example without explicit jurisdiction. Free text and a cross-border flag do not confirm EU law or court history.",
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
            [],
            missing=["public_scope", "public_issue", "public_proceedings", "public_contact",
                     "omb_age", "desired_outcome", "mobbing_stage"],
            abstain=True,
            notes="Legacy example without explicit jurisdiction. Free text and a cross-border flag do not confirm EU law or court history.",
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
        missing=["counterparty_type", "personal_purchase", "prior_company_contact", "seller_location"],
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

    # Bilingual guides use independent expected identifiers, never the active catalog.
    guides = [
        ('ferry', 'cancel', 'proc_ferry_cancel', 'Ματαίωση δρομολογίου', 'Cancelled sailing'),
        ('ferry', 'departure', 'proc_ferry_departure', 'Καθυστέρηση αναχώρησης', 'Departure delay'),
        ('ferry', 'arrival', 'proc_ferry_arrival', 'Καθυστερημένη άφιξη', 'Late ferry arrival'),
        ('ferry', 'connection', 'proc_ferry_connection', 'Έχασα το επόμενο πλοίο', 'Missed the connecting ferry'),
        ('ferry', 'change', 'proc_ferry_change', 'Θέλω να αλλάξω το ακτοπλοϊκό μου', 'Changing my ferry ticket'),
        ('ferry', 'interrupted', 'proc_ferry_interrupted', 'Μείναμε στο ενδιάμεσο λιμάνι', 'Stranded at an intermediate port'),
        ('ferry', 'boarding', 'proc_ferry_boarding', 'Δεν με άφησαν να επιβιβαστώ', 'Refused boarding at the port'),
        ('ferry', 'complaint', 'proc_ferry_complaint', 'Πού να στείλω το παράπονο για το πλοίο;', 'Ferry complaint form'),
        ('rail', 'cancel', 'proc_rail_cancel', 'Ακύρωση τρένου', 'Train cancellation'),
        ('rail', 'delay', 'proc_rail_delay', 'Καθυστέρηση τρένου', 'Train delay'),
        ('rail', 'connection', 'proc_rail_connection', 'Χαμένη ανταπόκριση', 'Missed train connection'),
        ('rail', 'change', 'proc_rail_change', 'Θέλω άλλη ώρα αναχώρησης', 'Changing a train ticket'),
        ('rail', 'pass', 'proc_rail_pass', 'Κάρτα και συχνές καθυστερήσεις', 'Repeated delays with a rail pass'),
        ('rail', 'access', 'proc_rail_access', 'Χρειάζομαι βοήθεια για να επιβιβαστώ', 'Boarding assistance'),
        ('rail', 'station', 'proc_rail_station', 'Δεν μπορώ να φτάσω στην αποβάθρα', 'Inaccessible train platform'),
        ('rail', 'complaint', 'proc_rail_complaint', 'Δεν απάντησαν στο παράπονο για το τρένο', 'Rail regulator complaint'),
        ('rail', 'urban', 'proc_rail_urban', 'Μετρό για το αεροδρόμιο', 'Athens airport metro'),
        ('bus', 'cancel', 'proc_bus_cancel', 'Ματαίωση λεωφορείου', 'Cancelled coach'),
        ('bus', 'delay', 'proc_bus_delay', 'Αναμονή στον σταθμό', 'Delay at the terminal'),
        ('bus', 'early', 'proc_bus_early', 'Πρόωρη αναχώρηση', 'Early departure'),
        ('bus', 'full', 'proc_bus_full', 'Είχα κράτηση αλλά δεν είχε θέση το ΚΤΕΛ', 'The coach was overbooked'),
        ('bus', 'breakdown', 'proc_bus_breakdown', 'Το λεωφορείο έμεινε στη διαδρομή', 'Breakdown on the road'),
        ('bus', 'change', 'proc_bus_change', 'Θέλω να αλλάξω την κράτησή μου στο ΚΤΕΛ', 'Changing a bus ticket'),
        ('bus', 'report', 'proc_bus_report', 'Πού να κάνω παράπονα για το λεωφορείο;', 'Review of a bus complaint'),
        ('bus', 'access', 'proc_bus_access', 'Χρειάζομαι βοήθεια για να ανέβω στο λεωφορείο', 'Accessible bus travel'),
        ('bus', 'bags', 'proc_bus_bags', 'Χάθηκε η βαλίτσα μου στο ΚΤΕΛ', 'Lost luggage on the coach'),
        ('tour', 'info', 'proc_tour_info', 'Ασαφής προσφορά πακέτου', 'Unclear package offer'),
        ('tour', 'change', 'proc_tour_change', 'Αλλαγή τιμής ή όρων πακέτου', 'Package price or terms changed'),
        ('tour', 'service', 'proc_tour_service', 'Παροχή που έλειπε στο ταξίδι', 'Missing package service'),
        ('tour', 'scope', 'proc_tour_scope', 'Έκλεισα πτήση και ξενοδοχείο χωριστά', 'Is my trip a package?'),
        ('tour', 'cancel', 'proc_tour_cancel', 'Θέλω να ακυρώσω το ταξίδι μου', 'Cancelling a package holiday'),
        ('tour', 'organiser', 'proc_tour_organiser', 'Το γραφείο ακύρωσε την εκδρομή', 'The organiser cancelled'),
        ('tour', 'transfer', 'proc_tour_transfer', 'Μπορεί να ταξιδέψει κάποιος άλλος;', 'Changing the traveller'),
        ('tour', 'insolvency', 'proc_tour_insolvency', 'Το πρακτορείο δεν μπορεί να πληρώσει', 'Insolvent organiser'),
        ('tour', 'help', 'proc_tour_help', 'Δεν μπορώ να επιστρέψω από τις διακοπές', 'Stranded on holiday'),
        ('tour', 'booking', 'proc_tour_booking', 'Έγινε λάθος στα στοιχεία μου', 'Booking error'),
        ('tour', 'claim', 'proc_tour_claim', 'Πού να απευθυνθώ για το πρακτορείο;', 'Travel agency complaint'),
        ('lease', 'defect', 'proc_lease_defect', 'Ελάττωμα στο μίσθιο', 'Defect in rented property'),
        ('lease', 'return', 'proc_lease_return', 'Παράδοση μισθίου', 'Returning the property'),
        ('lease', 'deposit', 'proc_lease_deposit', 'Επιστροφή εγγύησης', 'Return of rental deposit'),
        ('health', 'complaint', 'proc_health_complaint', 'Παράπονο για νοσοκομείο', 'Hospital complaint'),
        ('health', 'guidance', 'proc_health_guidance', 'Ενημέρωση ασθενούς', 'Patient rights information'),
        ('health', 'access', 'proc_health_access', 'Πρόσβαση χωρίς ασφάλιση', 'Access without insurance'),
        ('terms', 'renew', 'proc_terms_renew', 'Αυτόματη ανανέωση', 'Automatic renewal'),
        ('terms', 'penalty', 'proc_terms_penalty', 'Υψηλή χρέωση ακύρωσης', 'High cancellation charge'),
        ('terms', 'unilateral', 'proc_terms_unilateral', 'Μονομερής αλλαγή όρων', 'Unilateral change'),
        ('geo', 'redirect', 'proc_geo_redirect', 'Ανακατεύθυνση ιστοσελίδας', 'Website redirection'),
        ('geo', 'payment', 'proc_geo_payment', 'Απόρριψη μέσου πληρωμής', 'Payment method rejected'),
        ('geo', 'pickup', 'proc_geo_pickup', 'Άρνηση τοπικής παραλαβής', 'Local collection refused'),
        ('debt', 'frequency', 'proc_debt_frequency', 'Επαναλαμβανόμενες κλήσεις', 'Repeated debt calls'),
        ('debt', 'third', 'proc_debt_third', 'Γνωστοποίηση σε τρίτο', 'Disclosure to another person'),
        ('debt', 'hidden', 'proc_debt_hidden', 'Κλήση με απόκρυψη', 'Withheld caller ID'),
        ('bank_supervision', 'report', 'proc_bank_report', 'Εποπτική αναφορά', 'Supervisory report'),
        ('bank_supervision', 'mediation', 'proc_bank_mediation', 'Ατομική τραπεζική διαφορά', 'Individual banking dispute'),
    ]
    for family, choice, expected, el, en in guides:
        facts = {"sector": family, family + "_issue": choice}
        if family == "ferry":
            facts.update(ferry_service="line", ferry_route="gr")
        for language, text in (("el", el), ("en", en)):
            add(family, language, text, facts.copy(), [expected], cats=[family], tags=[family, language, "exact"])
        if family == "ferry":
            domestic_only = choice in {"change", "interrupted"}
            add(family, "en", en + " on an international route from Greece", dict(facts, ferry_route="cross"),
                [] if domestic_only else [expected], abstain=domestic_only,
                cats=[] if domestic_only else [family], tags=[family, "cross", "exact"])

    for facts, text in [
        ({"ferry_service": "open"}, "Open ticket without a sailing time"),
        ({"ferry_service": "cruise"}, "Cruise out of a Greek port"),
        ({"ferry_service": "tour"}, "Harbour sightseeing excursion"),
        ({"ferry_service": "line", "ferry_route": "other_eu"}, "Departure in another EU country"),
        ({"ferry_service": "line", "ferry_route": "elsewhere"}, "Both ports outside the EU"),
    ]:
        add("ferry", "en", text, dict(facts, sector="ferry", ferry_issue="arrival"), [], missing=[],
            abstain=True, tags=["ferry", "scope", "exact"])
    add("ferry", "el", "Άργησε να φτάσει το πλοίο της γραμμής.",
        dict(sector="ferry", ferry_issue="arrival", ferry_service="line"),
        [], missing=["ferry_route"], abstain=True, tags=["ferry", "unknown", "exact"])

    for family, text in [
        ('ferry', 'Πλοία'),
        ('rail', 'Τρένα'),
        ('bus', 'Λεωφορεία'),
        ('tour', 'Ταξιδιωτικά πακέτα'),
        ('lease', 'Ενοίκιο'),
        ('health', 'Υγεία'),
        ('terms', 'Συμβάσεις'),
        ('geo', 'Αγορές στην ΕΕ'),
        ('debt', 'Οχλήσεις'),
        ('bank_supervision', 'Εποπτεία τραπεζών'),
    ]:
        missing = [family + "_issue"]
        if family == "ferry":
            missing = ["ferry_service", "ferry_route", "ferry_issue"]
        add(family, "el", text, {"sector": family}, [], missing=missing,
            abstain=True, tags=[family, "unknown", "exact"])

    # Jurisdiction, court history and unknown facts are separate concerns.
    public_gr = dict(sector="public_admin", counterparty_type="public_authority", public_scope="gr",
                     public_issue="ordinary", public_proceedings="none", public_contact="unresolved", omb_age="six")
    add("public_admin", "el", "Ο δήμος στην Ελλάδα καθυστερεί να απαντήσει.",
        dict(public_gr, desired_outcome="individual_redress"),
        ['proc_synigoros_politi'], missing=[], abstain=False,
        cats=['public_admin'], tags=["public_admin", "exact"])
    add("public_admin", "el", "Ζητώ έλεγχο για παρατυπία σε ελληνική δημόσια υπηρεσία.",
        dict(public_gr, desired_outcome="supervisory_report"),
        ['proc_synigoros_politi', 'proc_aead_transparency'], missing=[], abstain=False,
        cats=['public_admin'], tags=["public_admin", "exact"])
    add("public_admin", "en", "My local office has kept me waiting for two months. I have not taken it to court.",
        public_gr,
        ['proc_synigoros_politi'], missing=['desired_outcome'], abstain=False,
        cats=['public_admin'], tags=["public_admin", "exact"])
    add("public_admin", "en", "A public authority in another EU country denied recognition of a diploma. No court case.",
        {'sector': 'public_admin', 'counterparty_type': 'public_authority', 'public_scope': 'eu_right', 'public_proceedings': 'none'},
        ['proc_solvit_eu_public'], missing=[], abstain=False,
        cats=['public_admin'], tags=["public_admin", "exact"])
    add("public_admin", "el", "Διασυνοριακή διαφορά με δημόσια υπηρεσία της ΕΕ. Έχει γίνει προσφυγή στο δικαστήριο.",
        {'sector': 'public_admin', 'counterparty_type': 'public_authority', 'public_scope': 'eu_right', 'public_proceedings': 'pending'},
        [], missing=[], abstain=True,
        cats=[], tags=["public_admin", "exact"])
    add("public_admin", "greeklish", "Arxi allis xoras tis EE. Den ksero an exei ginei prosfygi.",
        {'sector': 'public_admin', 'counterparty_type': 'public_authority', 'public_scope': 'eu_right'},
        [], missing=['public_proceedings'], abstain=True,
        cats=[], tags=["public_admin", "exact"])
    add("public_admin", "el", "Αρχή εκτός Ευρώπης.",
        {'sector': 'public_admin', 'counterparty_type': 'public_authority', 'public_scope': 'other'},
        [], missing=[], abstain=True,
        cats=[], tags=["public_admin", "exact"])
    add("public_admin", "en", "Purchase from a private business, despite selecting public services.",
        {'sector': 'public_admin', 'counterparty_type': 'private_business'},
        [], missing=[], abstain=True,
        cats=[], tags=["public_admin", "exact"])
    add("public_admin", "el", "Δεν ξέρω ποια δημόσια αρχή είναι αρμόδια.",
        {'sector': 'public_admin', 'counterparty_type': 'public_authority'},
        [], missing=['public_scope', 'public_issue', 'public_proceedings', 'public_contact',
                     'omb_age', 'desired_outcome', 'mobbing_stage'], abstain=True,
        cats=[], tags=["public_admin", "exact"])
    add("public_admin", "greeklish", "Dikaioma tis EE se alli xora, den piga se dikastirio.",
        {'sector': 'public_admin', 'counterparty_type': 'public_authority', 'public_scope': 'eu_right', 'public_proceedings': 'none'},
        ['proc_solvit_eu_public'], missing=[], abstain=False,
        cats=['public_admin'], tags=["public_admin", "exact"])
    add("public_admin", "el", "Δεν έχω καταθέσει αγωγή. Δεν ξέρω τι ισχύει για την άλλη διαδικασία.",
        {'sector': 'public_admin', 'counterparty_type': 'public_authority', 'public_scope': 'eu_right', 'court_filed': False},
        [], missing=['public_proceedings'], abstain=True,
        cats=[], tags=["public_admin", "exact", "legacy_court_answer"])
    # Boundary cases deliberately keep old, incomplete fact sets as well as fully
    # answered examples. Historical booleans cannot establish seller or court scope.
    for text, incomplete in [
        ("Old domestic flag only", dict(sector="consumer", prior_company_contact=True, cross_border_eu=False, pending_in_court=False)),
        ("Old EU flag only", dict(sector="consumer", prior_company_contact=True, cross_border_eu=True)),
        ("Former bank screen asked only about pending cases", dict(sector="banking", prior_company_contact=True, pending_in_court=False)),
        ("Online purchase without seller status", dict(sector="consumer", contract_channel="online", event_date="2026-12-20")),
        ("Unknown seller of a defective item", dict(sector="consumer", issue_type="defect", event_date="2026-06-01")),
        ("Supervisory request without a seller", dict(sector="consumer", desired_outcome="supervisory_report")),
        ("Unknown party for a subscription", dict(sector="consumer", issue_type="digital_content")),
    ]:
        add("incomplete", "en", text, incomplete, [], abstain=True)

    for location, text in [("norway", "Αγορά από Νορβηγία"), ("iceland", "Αγορά από Ισλανδία"), ("uk", "Αγορά από Ηνωμένο Βασίλειο")]:
        add("consumer_scope", "el", text, {**cross_border, "seller_location": location}, ["proc_ecc_greece_cross_border"])
    add("consumer_scope", "el", "Δεν έχω γράψει στο κατάστημα.", {**shopping, "prior_company_contact": False},
        ["proc_consumer_merchant_step1"])
    for text, base, changes in [
        ("Public authority in Greece", domestic, {"counterparty_type": "public_authority"}),
        ("Public authority abroad", cross_border, {"counterparty_type": "public_authority"}),
        ("Private seller", cross_border, {"counterparty_type": "individual"}),
        ("Professional purchase", domestic, {"personal_purchase": False}),
        ("Trader outside scope", cross_border, {"seller_location": "other"}),
        ("Trader location unknown", dispute, {}),
        ("No lawful transaction document", domestic, {"lawful_receipt": False}),
        ("Court proceedings already started in Greece", domestic, {"court_filed": True}),
        ("Court proceedings abroad pending", cross_border, {"pending_in_court": True}),
        ("No proof of purchase", cross_border, {"purchase_proof": False}),
        ("Resident outside Greece", cross_border, {"resident_gr": False}),
        ("Seller resolved the problem", cross_border, {"unresolved": False}),
        ("Court already examined the dispute", mediation, {"financial_proceedings": True}),
        ("Participant status unknown", bank, {"prior_company_contact": True}),
        ("Provider does not participate", mediation, {"participating_provider": False}),
        ("Request for debt restructuring", mediation, {"bank_dispute": "restructuring"}),
    ]:
        add("mediation_boundary", "en", text, {**base, **changes}, [], abstain=True)
    for text, data, expected in [
        ("Δήλωσα τη ζημιά και θέλω να παραπονεθώ για πρώτη φορά.",
         dict(sector="insurance", insurance_role=True, prior_company_contact=False), "proc_insurer_first"),
        ("Πέρασαν 50 ημέρες από την αιτίαση χωρίς απάντηση. Θέλω έλεγχο.", supervision, "proc_insurer_supervision"),
        ("Θέλω αναλυτική κατάσταση της οφειλής από τον διαχειριστή.", request, "proc_servicer_breakdown"),
        ("Έχω ήδη λάβει τα στοιχεία του δανείου.", dict(request, statement_provided=True), "proc_servicer_records"),
    ]:
        add("finance", "el", text, data, [expected], cats=["banking_finance"], tags=["finance", "exact"])
    for text, data in [
        ("The insurer has already resolved it", dict(supervision, finance_unresolved=False)),
        ("No evidence of a late or unsubstantiated reply", dict(supervision, insurance_reply="reasoned")),
        ("No stated role in the insurance policy", dict(supervision, insurance_role=False)),
        ("Insurance action already before a court", dict(settlement, court_filed=True)),
        ("Private mediation outside the filing period", dict(settlement, insurance_in_time=False)),
        ("Commercial policy", dict(settlement, insurance_private=False)),
        ("Insurer based abroad", dict(settlement, insurer_in_gr=False)),
        ("Insurance transaction without valid proof", dict(settlement, insurance_receipt=False)),
        ("Ineligible business", dict(mediation, bank_applicant=False)),
        ("Financial mediation outside its filing period", dict(mediation, bank_in_time=False)),
        ("Bank dispute already settled", dict(mediation, finance_unresolved=False)),
        ("Unauthorised third party", dict(request, borrower_role=False)),
    ]:
        add("finance", "en", text, data, [], abstain=True)
    for key in ["financial_proceedings", "participating_provider", "bank_dispute",
                "finance_unresolved", "bank_in_time", "bank_applicant"]:
        incomplete = {k: v for k, v in mediation.items() if k != key}
        add("banking", "en", "Missing check " + key, incomplete, [], missing=[key],
            abstain=True, tags=["banking", "unknown", "exact"])
    for issue, text in [
        ("calls", "Με καλούν για διαφημίσεις ενώ έχω γραφτεί στο μητρώο."),
        ("messages", "Μου στέλνουν διαφημιστικά SMS παρά την αντίρρησή μου."),
        ("processing", "Κάμερα καταγράφει την είσοδο του διαμερίσματός μου."),
    ]:
        add("privacy", "el", text, {"sector": "privacy", "privacy_issue": issue},
            ["proc_dpa_" + issue], cats=["privacy"], tags=["privacy", "exact"])
    systems = {"sector": "privacy", "privacy_issue": "systems"}
    for system, text in [
        ("sis", "Access to my Schengen Information System record"),
        ("vis", "Correct my national visa record"),
        ("eurodac", "Who holds the Eurodac record?"),
        ("ekana", "Ask to have my EKANA entry removed"),
    ]:
        add("privacy_system", "en", text, {**systems, "privacy_system": system},
            ["proc_dpa_" + system], cats=["privacy"], tags=["privacy_system", "exact"])
    platform = {"sector": "digital_services"}
    for issue, where, key, text in [
        ("report", None, "notice", "Report illegal content"),
        ("appeal", None, "platform_review", "The platform suspended my account"),
        ("complaint", True, "platform", "No way to flag content in Greece"),
        ("complaint", False, "coordinator", "Where do I file from another EU country?"),
    ]:
        facts = {**platform, "digital_issue": issue}
        if where is not None:
            facts["digital_in_greece"] = where
        add("digital_services", "en", text, facts, ["proc_dsa_" + key],
            cats=["digital_services"], tags=["digital_services", "exact"])
    for facts, missing in [
        ({"sector": "privacy"}, ["privacy_issue"]),
        ({"sector": "privacy", "prior_company_contact": True}, ["privacy_issue"]),
        (systems, ["privacy_system"]),
        (platform, ["digital_issue"]),
        ({**platform, "digital_issue": "complaint"}, ["digital_in_greece"]),
    ]:
        add("privacy_boundaries", "en", "I am unsure about " + missing[0], facts, [],
            missing=missing, abstain=True)

    # Each explanation has a hand-specified trigger. A partial application, another
    # authority or an expired procedural window never decides the underlying claim.
    def check_reasons(text: str, data: dict, procedure: str, keys: list[str], routes: list[str] | None = None):
        add("explained", "en", text, data, routes or [], abstain=not routes)
        cases[-1]["expected_explanations"] = [
            f"proc_{procedure}/{key}/{str(data[key]).lower()}" for key in keys
        ]

    shop = "consumer_merchant_step1"
    adr = "synigoros_katanaloti_adr"
    ecc = "ecc_greece_cross_border"
    for kind in ("individual", "public_authority"):
        check_reasons("I did not buy it from a trader", dict(domestic, counterparty_type=kind),
                      shop, ["counterparty_type"])
    check_reasons("My shop bought supplies", dict(shopping, personal_purchase=False), shop, ["personal_purchase"])
    check_reasons("I changed my mind about a shop purchase",
                  dict(shopping, issue_type="change_mind", contract_channel="store", prior_company_contact=False),
                  "consumer_withdrawal_14d", ["contract_channel"], ["proc_consumer_merchant_step1"])
    check_reasons("They fixed the issue", dict(dispute, unresolved=False), adr, ["unresolved"])
    check_reasons("No receipt, court case and out of time", dict(
        domestic, lawful_receipt=False, court_filed=True, consumer_year_passed=True
    ), adr, ["lawful_receipt", "court_filed", "consumer_year_passed"])
    check_reasons("Exactly one year since I learnt about it", domestic.copy(), adr, [], ["proc_" + adr])
    check_reasons("The seller is based outside the network", dict(dispute, seller_location="other"),
                  ecc, ["seller_location"])
    check_reasons("Court dispute abroad with no transaction record", dict(
        cross_border, resident_gr=False, purchase_proof=False, pending_in_court=True
    ), ecc, ["resident_gr", "purchase_proof", "pending_in_court"])

    for sector in ("telecom", "courier"):
        follow = dict(sector=sector, prior_company_contact=True)
        check_reasons("My provider resolved it", dict(follow, eett_unresolved=False),
                      "eett_" + sector + "_escalation", ["eett_unresolved"])
    tel = dict(sector="telecom", prior_company_contact=True, eett_unresolved=True)
    check_reasons("I have no reference", dict(tel, telecom_reference=False),
                  "eett_telecom_escalation", ["telecom_reference"])
    parcel = dict(tel, sector="courier")
    post = "eett_courier_escalation"
    check_reasons("My complaint was late", dict(parcel, postal_in_time=False, postal_committee=False),
                  post, ["postal_in_time"])
    check_reasons("No committee request", dict(parcel, postal_in_time=True, postal_committee=False),
                  post, ["postal_committee"])
    check_reasons("I am not sure when I wrote to them", dict(parcel, postal_in_time="  "), post, [])
    check_reasons("I wrote outside the portal",
                  dict(sector="energy", prior_company_contact=True, energy_on_portal=False),
                  "raaey_energy_complaint", ["energy_on_portal"])
    for reply in ("waiting", "satisfied", "late", "incomplete"):
        check_reasons("Status of my data request", dict(
            sector="privacy", privacy_issue="rights", prior_company_contact=True, privacy_reply=reply
        ), "dpa_complaint", ["privacy_reply"] if reply in ("waiting", "satisfied") else [],
            ["proc_dpa_complaint"] if reply in ("late", "incomplete") else [])
    for change in (
        dict(finance_unresolved=False), dict(financial_proceedings=True), dict(bank_applicant=False),
        dict(participating_provider=False), dict(bank_dispute="restructuring"),
        dict(bank_dispute="policy"), dict(bank_in_time=False)
    ):
        check_reasons("Check this financial complaint", dict(mediation, **change),
                      "hobis_mediation", list(change))
    check_reasons("I lack authority to act", dict(request, borrower_role=False),
                  "servicer_breakdown", ["borrower_role"])
    check_reasons("I have no role under this policy", dict(insured, insurance_role=False),
                  "insurer_first", ["insurance_role"])
    for change in (
        dict(court_filed=True), dict(finance_unresolved=False), dict(insurance_private=False),
        dict(insurer_in_gr=False), dict(insurance_receipt=False), dict(insurance_in_time=False)
    ):
        check_reasons("Check access to mediation for my insurance dispute", dict(settlement, **change),
                      "insurance_dispute", list(change))
    for reply in ("waiting", "reasoned"):
        check_reasons("Check whether I can complain about my insurer", dict(supervision, insurance_reply=reply),
                      "insurer_supervision", ["insurance_reply"])
    for kind in ("individual", "private_business"):
        check_reasons("This is not a public body", dict(sector="public_admin", counterparty_type=kind),
                      "synigoros_politi", ["counterparty_type"])
    public = dict(sector="public_admin", counterparty_type="public_authority")
    check_reasons("Neither of those jurisdictions", dict(public, public_scope="other"),
                  "synigoros_politi", ["public_scope"])
    check_reasons("Already raised in court", dict(public, public_scope="eu_right", public_proceedings="pending"),
                  "solvit_eu_public", ["public_proceedings"])

    # Checks about the underlying entitlement do not decide the contact route.
    flight = dict(sector="flight", flight_route="gr", flight_issue="delay", event_date="2026-10-12")
    air = "airline_eu261_step1"
    authority = "hcaa_eu261_escalation"
    for where in ("foreign", "outside", "special"):
        check_reasons("Check this route", dict(sector="flight", flight_route=where), air, ["flight_route"])
    for problem in ("own", "earlier"):
        check_reasons("I changed my plans or the time changed", dict(flight, flight_issue=problem), air, ["flight_issue"])
    prior_air = dict(flight, prior_company_contact=True)
    for where in ("eu", "to_eu", "connection"):
        check_reasons("I have contacted the airline", dict(prior_air, flight_route=where), authority, ["flight_route"])
    for reply in ("waiting", "settled"):
        check_reasons("Do I still need the Greek authority?", dict(prior_air, flight_reply=reply), authority, ["flight_reply"])
    for issue, question, answers in [
        ("delay", "arrival_delay", ["under", "long", "waiting", "skipped"]),
        ("cancel", "cancel_notice", ["early", "week", "late"]),
        ("refused", "boarding_reason", ["refusal", "advance", "volunteer", "documents", "missed"]),
        ("downgrade", "lower_class", [True, False]),
    ]:
        for answer in answers:
            data = dict(flight, flight_issue=issue, prior_company_contact=False)
            data[question] = answer
            add("flight_rights", "en", "What can I ask the airline for?", data, ["proc_" + air],
                cats=["travel_transport"], tags=["flight_rights", "exact"])
            cases[-1]["expected_advice"] = [f"proc_{air}/{question}/{str(answer).lower()}"]
    for window in ("late", "week"):
        for accepted in (False, True):
            replacement = "replacement_" + window
            data = dict(prior_air, flight_issue="cancel", cancel_notice=window, flight_reply="dispute")
            data[replacement] = accepted
            add("flight_rights", "el", "Άλλαξαν και την ώρα αναχώρησης και την ώρα άφιξης",
                data, ["proc_" + authority], cats=["travel_transport"], tags=["flight_rights"])
            cases[-1]["expected_advice"] = [
                f"proc_{air}/cancel_notice/{window}", f"proc_{air}/{replacement}/{str(accepted).lower()}"
            ]
    for stale in (
        dict(flight, cancel_notice="late", replacement_late=True),
        dict(flight, flight_issue="cancel", replacement_week=True),
        dict(flight, flight_issue="downgrade", boarding_reason="documents"),
    ):
        add("flight_rights", "en", "I corrected my earlier answer",
            dict(stale, prior_company_contact=False), ["proc_" + air], tags=["exact"])
        cases[-1]["expected_advice"] = []
    sailing = dict(sector="ferry", ferry_service="line", ferry_route="gr")
    for option in ("open", "cruise", "tour"):
        check_reasons("Do these sailing rules apply to my ticket?",
                      dict(sector="ferry", ferry_service=option), "ferry_complaint", ["ferry_service"])
    for departure in ("other_eu", "elsewhere"):
        check_reasons("Can I use the Greek form?", dict(sailing, ferry_route=departure),
                      "ferry_complaint", ["ferry_route"])
    for issue in ("change", "interrupted"):
        check_reasons("The service is international", dict(sailing, ferry_route="cross", ferry_issue=issue),
                      "ferry_" + issue, ["ferry_route"])

    def sailing_case(issue: str, selected: dict, **obsolete):
        route = "proc_ferry_" + issue
        data = dict(sailing, ferry_issue=issue, **selected, **obsolete)
        add("ferry", "el", "Ποια επιλογή έχω μετά την αλλαγή στο ταξίδι μου;", data,
            [route], cats=["ferry"], tags=["ferry", "exact"])
        cases[-1]["expected_advice"] = [f"{route}/{key}/{answer}" for key, answer in selected.items()]

    for issue, question, answers in [
        ("cancel", "ferry_choice", ["pending", "refund", "rerouted"]),
        ("departure", "ferry_wait", ["within", "over", "ban"]),
        ("arrival", "ferry_late_reason", ["weather", "extra", "known", "other"]),
        ("boarding", "ferry_boarding", ["volunteer", "capacity", "access", "other"]),
        ("complaint", "ferry_complaint", ["soon", "late", "waiting", "unresolved", "escalated"]),
        ("change", "ferry_change", ["changed", "force", "return", "move"]),
    ]:
        for answer in answers:
            sailing_case(issue, {question: answer})
    for band in ("short", "medium", "long", "extended"):
        for late in ("under", "standard", "double"):
            sailing_case("arrival", {"sailing_length": band, "ferry_late_" + band: late})
    for price in ("full", "week", "half", "less"):
        sailing_case("change", dict(ferry_change="return", ferry_return=price))
    sailing_case("arrival", dict(sailing_length="medium", ferry_late_medium="standard",
                                 ferry_late_reason="weather"), ferry_late_short="double")
    sailing_case("arrival", {}, ferry_late_long="under", ferry_change="return")
    sailing_case("change", dict(ferry_change="changed"), ferry_return="full")
    sailing_case("cancel", {}, ferry_wait="ban", ferry_late_reason="known")

    def rail_case(issue: str, selected: dict, **obsolete):
        route = "proc_rail_" + issue
        data = dict(sector="rail", rail_issue=issue, **selected, **obsolete)
        add("rail", "el", "Ποια διαδικασία ισχύει για τη δική μου διαδρομή με το τρένο;", data,
            [route], cats=["rail"], tags=["rail", "exact"])
        cases[-1]["expected_advice"] = [f"{route}/{key}/{answer}" for key, answer in selected.items()]

    for issue in ("cancel", "delay"):
        rail_case(issue, dict(rail_progress="brief"), rail_cause="known", rail_late="two")
        rail_case(issue, dict(rail_progress="refund"), rail_wait="after", rail_late="one")
        for wait in ("before", "after", "offered"):
            rail_case(issue, dict(rail_progress="waiting", rail_wait=wait))
        for band, cause in [("under", "known"), ("one", "strike"), ("two", "exception"),
                            ("one", "other"), ("one", "technical")]:
            rail_case(issue, dict(rail_progress="travel", rail_late=band, rail_cause=cause), rail_still="more")
        for extra in ("limit", "over", "more"):
            rail_case(issue, dict(rail_progress="travel", rail_late="two", rail_cause="technical", rail_still=extra))
        rail_case(issue, {}, rail_wait="before", rail_cause="other", rail_still="over")
    for issue, question, answers in [
        ("connection", "rail_contract", ["carrier", "seller", "notice", "separate"]),
        ("access", "rail_access", ["ahead", "soon", "denied", "aid"]),
        ("urban", "rail_urban", ["oasa", "airport", "city"]),
        ("station", "rail_reply", ["initial", "expired", "open", "silent", "denied", "late"]),
        ("complaint", "rail_reply", ["initial", "expired", "open", "silent", "denied", "late"]),
    ]:
        for answer in answers:
            rail_case(issue, {question: answer})
    for change in ("restricted", "discount", "move"):
        rail_case("change", dict(rail_change=change), rail_return="early")
    for lead in ("early", "exact", "regular", "near", "late"):
        rail_case("change", dict(rail_change="ordinary", rail_return=lead))
    for duration in ("short", "urban"):
        rail_case("pass", dict(rail_pass=duration), rail_list="included")
    for status in ("included", "absent", "unpublished"):
        rail_case("pass", dict(rail_pass="regular", rail_list=status))


    def coach_case(issue: str, selected: dict, **obsolete):
        route = "proc_bus_" + issue
        data = dict(sector="bus", bus_issue=issue, **selected, **obsolete)
        add("bus", "el", "Τι ισχύει για τη δική μου μετακίνηση με λεωφορείο;", data,
            [route], cats=["bus"], tags=["bus", "exact"])
        cases[-1]["expected_advice"] = [f"{route}/{key}/{answer}" for key, answer in selected.items()]

    # Old answers may arrive from a saved case even when an upstream choice has changed.
    fixed = dict(bus_line="long", bus_ticket="fixed")
    at_station = dict(fixed, bus_point="terminal")
    for issue in ("cancel", "delay", "early", "full", "breakdown"):
        for line in ("short", "occasional", "other"):
            coach_case(issue, dict(bus_line=line), bus_ticket="fixed", bus_wait="over",
                       bus_point="terminal", bus_length="over", bus_offer="none")
        coach_case(issue, dict(bus_line="long", bus_ticket="open"), bus_wait="over", bus_offer="none")
    for issue in ("cancel", "delay", "early"):
        for duration in ("under", "over"):
            coach_case(issue, dict(at_station, bus_length=duration))
        coach_case(issue, dict(fixed, bus_point="stop"), bus_length="over", bus_offer="none")
    for wait in ("up", "mid", "waiting"):
        coach_case("delay", dict(at_station, bus_wait=wait), bus_offer="none")
    for offer in ("choice", "none"):
        coach_case("delay", dict(at_station, bus_wait="over", bus_offer=offer))
        for issue in ("cancel", "early"):
            coach_case(issue, dict(at_station, bus_offer=offer))
        coach_case("full", dict(fixed, bus_offer=offer))
    coach_case("breakdown", fixed, bus_wait="over", bus_offer="none")
    coach_case("change", dict(bus_reserved="other"), bus_change="early")
    for lead in ("early", "late", "gone", "switch"):
        coach_case("change", dict(bus_reserved="seat", bus_change=lead))
    for line in ("long", "short", "occasional", "other"):
        coach_case("access", dict(bus_line=line), bus_ticket="fixed")
    for service in ("domestic", "athens", "salonika", "tourism"):
        coach_case("report", dict(bus_service=service))
    for stage in ("initial", "expired", "pending", "silent", "review", "past", "authority"):
        coach_case("report", dict(bus_stage=stage))
    for help_type in ("request", "late", "refusal"):
        coach_case("access", dict(bus_help=help_type))
    for kind in ("checked", "accident", "equipment", "other"):
        coach_case("bags", dict(bus_bag=kind))


    def holiday_case(issue: str, selected: dict, **obsolete):
        route = "proc_tour_" + issue
        data = dict(sector="tour", tour_issue=issue, **selected, **obsolete)
        add("tour", "el", "Ποια βήματα μπορώ να κάνω για το ταξίδι μου;", data,
            [route], cats=["tour"], tags=["tour", "exact"])
        cases[-1]["expected_advice"] = [f"{route}/{key}/{answer}" for key, answer in selected.items()]

    for use in ("day", "group", "business"):
        holiday_case("scope", dict(tour_use=use), tour_mix="sites", tour_link="full")
    for mix in ("single", "combo", "extra", "separate"):
        holiday_case("scope", dict(tour_use="regular", tour_mix=mix), tour_link="full")
    for link in ("full", "part", "late"):
        holiday_case("scope", dict(tour_use="regular", tour_mix="sites", tour_link=link))
    for kind in ("before", "fee", "copy"):
        holiday_case("info", dict(tour_info=kind))
    for kind in ("drop", "major", "minor"):
        holiday_case("change", dict(tour_kind=kind), tour_notice="ahead", tour_clause="yes", tour_percent="high")
    for notice in ("late", "missing"):
        holiday_case("change", dict(tour_kind="price", tour_notice=notice), tour_clause="yes", tour_percent="low")
    timely = dict(tour_kind="price", tour_notice="ahead")
    for clause in ("no", "unsure"):
        holiday_case("change", dict(timely, tour_clause=clause), tour_percent="high")
    for band in ("high", "low", "unsure"):
        holiday_case("change", dict(timely, tour_clause="yes", tour_percent=band))
    for solution in ("new", "urgent", "expired", "offer"):
        holiday_case("service", dict(tour_solution=solution), tour_clock="older")
    for age in ("recent", "older", "missing"):
        holiday_case("service", dict(tour_solution="back", tour_clock=age))
        holiday_case("claim", dict(tour_action="claim", tour_clock=age))
    for ground in ("personal", "online", "started"):
        holiday_case("cancel", dict(tour_cancel=ground), tour_door="in_time", tour_risk="serious")
    for risk in ("serious", "known", "unknown"):
        holiday_case("cancel", dict(tour_cancel="risk", tour_risk=risk), tour_door="past")
    for window in ("in_time", "past"):
        holiday_case("cancel", dict(tour_cancel="door", tour_door=window), tour_risk="known")
    for cause in ("risk", "other"):
        holiday_case("organiser", dict(tour_reason=cause), tour_span="long", tour_long_notice="timely")
    for span in ("short", "week", "long"):
        key = f"tour_{span}_notice"
        others = {f"tour_{old}_notice": "late" for old in ("short", "week", "long") if old != span}
        for window in ("late", "timely"):
            holiday_case("organiser", dict(tour_reason="few", tour_span=span) | {key: window}, **others)
    for offer in ("voucher", "money", "paid"):
        holiday_case("organiser", dict(tour_voucher=offer), tour_span="long")
    for band in ("early", "late"):
        holiday_case("transfer", dict(tour_transfer=band))
    for policy in ("policy", "before", "abroad", "linked"):
        holiday_case("insolvency", dict(tour_insurance=policy))
    for need in ("local", "nights", "charge"):
        holiday_case("help", dict(tour_help=need))
    for entry in ("agent", "site", "mine"):
        holiday_case("booking", dict(tour_booking=entry))
    for action in ("domestic", "abroad", "check"):
        holiday_case("claim", dict(tour_action=action), tour_clock="older")

    # A missing answer never chooses a disclosure or a remedy.
    for facts in ({}, {"wants_anonymous": False}, {"labour_goal": "dispute"},
                  {"labour_goal": "inspection", "labour_dismissal": True}):
        add("labour_unknown", "el", "Δεν έχω αποφασίσει πώς να προχωρήσω.",
            dict(facts, sector="labour"), [], abstain=True)
        cases[-1]["expected_advice"] = []
    for name, facts, prompt in [
        ("named_dispute", {"wants_anonymous": False, "labour_goal": "dispute"},
         "Θέλω να συζητήσω τη διαφορά μου με τον εργοδότη και τον επιθεωρητή."),
        ("named_report", {"wants_anonymous": False, "labour_goal": "inspection"},
         "Θέλω να γίνει έλεγχος στην επιχείρηση. Θα δώσω το όνομά μου."),
        ("anonymous_report", {"wants_anonymous": True},
         "Δεν θέλω να δώσω το όνομά μου για τον έλεγχο."),
        ("anonymous_report", {"wants_anonymous": True, "labour_goal": "dispute"},
         "Άλλαξα γνώμη, θέλω να μείνω ανώνυμος."),
    ]:
        for dismissal in ({}, {"labour_dismissal": False}, {"labour_dismissal": True}):
            procedure = "proc_hli_" + name
            add("labour_check", "el", prompt, dict(facts, sector="labour", **dismissal),
                [procedure], cats=["labour"], tags=["exact"])
            cases[-1]["expected_advice"] = (
                [procedure + "/labour_dismissal/true"] if dismissal.get("labour_dismissal") else []
            )
            cases[-1]["expected_explanations"] = (
                ["proc_hli_named_dispute/wants_anonymous/true"] if facts["wants_anonymous"] else []
            )
    ombudsman = "proc_synigoros_politi"
    equal = "proc_public_equality"
    oversight = "proc_aead_transparency"
    union = "proc_solvit_eu_public"
    first = "proc_public_first"

    def public_case(text, data, expected, reasons=(), missing=(), advice=()):
        add("public_admin", "el", text, data, list(expected), missing=list(missing), abstain=not expected,
            cats=["public_admin"], tags=["public_admin", "exact"])
        cases[-1]["expected_explanations"] = list(reasons)
        cases[-1]["expected_advice"] = list(advice)

    for proceeding in ("none", "pending", None, "closed", "tribunal", "judgment"):
        for goal in ("individual_redress", "supervisory_report", None):
            data = dict(public_gr, public_scope="gr_eu")
            missing, expected, reasons = [], [], []
            if proceeding is None:
                del data["public_proceedings"]
                missing.append("public_proceedings")
            else:
                data["public_proceedings"] = proceeding
                if proceeding == "none":
                    expected.append(union)
                else:
                    reasons.append(f"{union}/public_proceedings/{proceeding}")
                if proceeding == "pending":
                    reasons.append(f"{ombudsman}/public_proceedings/pending")
                elif proceeding == "judgment":
                    reasons.append(f"{first}/public_proceedings/judgment")
                    del data["public_contact"], data["omb_age"]
                else:
                    expected.append(ombudsman)
            if proceeding != "judgment":
                if goal is None:
                    missing.append("desired_outcome")
                else:
                    data["desired_outcome"] = goal
                    if goal == "supervisory_report" and proceeding is not None:
                        expected.append(oversight)
            elif goal is not None:
                continue
            public_case("Η υπηρεσία στην Ελλάδα δεν αναγνωρίζει τον χρόνο ασφάλισης από εργασία σε άλλη χώρα της ΕΕ.",
                        data, expected, reasons, missing)
    local = dict(public, public_scope="gr")
    for topic in ("ordinary", "equality"):
        req = dict(local, public_issue=topic, public_proceedings="none")
        public_case("Δεν έχω καταθέσει ακόμη αίτημα.", dict(req, public_contact="first"), [first])
        public_case("Κατέθεσα μόλις χτες την αίτηση.", dict(req, public_contact="waiting"),
                    [], [f"{first}/public_contact/waiting"])
        public_case("Θέλω να αλλάξει η απόφαση του δικαστηρίου.",
                    dict(req, public_proceedings="judgment"), [], [f"{first}/public_proceedings/judgment"])
        reported = dict(req, public_contact="unresolved")
        route = equal if topic == "equality" else ombudsman
        if topic == "ordinary":
            reported["desired_outcome"] = "individual_redress"
        public_case("Δεν θυμάμαι πότε έμαθα για την απόφαση.", reported, [], missing=["omb_age"])
        public_case("Έκανα και ενδικοφανή προσφυγή την προηγούμενη εβδομάδα.",
                    dict(reported, omb_age="six", omb_appeal=True), [route], advice=[f"{route}/omb_appeal/true"])
        for age in ("year", "older"):
            allowed = topic == "equality" and age == "year"
            public_case("Έμαθα τα γεγονότα πριν από αρκετούς μήνες.", dict(reported, omb_age=age),
                        [route] if allowed else [], [] if allowed else [f"{route}/omb_age/{age}"])
    public_case("Υπάρχει διάκριση και εκκρεμεί δίκη. Θέλω να ελέγξω αν μπορώ ακόμη να απευθυνθώ στον Συνήγορο.",
                dict(public_gr, public_issue="equality", public_proceedings="pending"), [equal])
    public_case("Έμαθα την απόφαση πριν 8 μήνες και θέλω έλεγχο της υπηρεσίας.",
                dict(public_gr, omb_age="year", desired_outcome="supervisory_report"),
                [oversight], [f"{ombudsman}/omb_age/year"])
    for kind in ("status", "independent"):
        public_case("Θέλω έλεγχο της απόφασης.", dict(local, public_issue=kind),
                    [], [f"{ombudsman}/public_issue/{kind}"])
    harass = dict(local, public_issue="harassment")
    public_case("Με παρενοχλούν στην υπηρεσία.", harass, [], missing=["mobbing_stage"])
    public_case("Δεν το έχω αναφέρει.", dict(harass, mobbing_stage="first"), ["proc_public_harassment_first"])
    public_case("Εδώ και τρεις μήνες δεν έχει γίνει καμία ενέργεια.", dict(harass, mobbing_stage="idle"),
                ["proc_nta_harassment"])
    for when in ("recent", "active"):
        public_case("Έχω ήδη κάνει την αναφορά στην υπηρεσία.", dict(harass, mobbing_stage=when),
                    [], [f"proc_nta_harassment/mobbing_stage/{when}"])
    return cases


def main() -> int:
    cases = build_cases()
    if sys.argv[1:] == ["--check"]:
        if json.loads(OUT_PATH.read_text(encoding="utf-8")) != cases:
            print("Golden cases differ from the seed generator.")
            return 1
        print(f"Verified {len(cases)} synthetic examples.")
        return 0
    if sys.argv[1:]:
        raise SystemExit("Expected no arguments or --check")
    if OUT_PATH.exists() and any(
        case.get("review_status") != "synthetic_seed"
        for case in json.loads(OUT_PATH.read_text(encoding="utf-8"))
    ):
        raise SystemExit("Refusing to overwrite reviewed cases.")
    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUT_PATH.write_text(json.dumps(cases, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")
    print(f"Generated {len(cases)} golden seed scenarios in {OUT_PATH}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
