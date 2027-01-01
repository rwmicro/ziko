import unittest

import triage
from triage import Faille


def faille(gravite="moyenne", correctif="2.0", cve="CVE-2026-0001"):
    return Faille(cve, (cve,), "lib", "1.0", correctif, gravite, "test")


class Niveau(unittest.TestCase):
    def test_exploitee_meme_sans_correctif(self):
        self.assertEqual(triage.niveau(faille("basse", ""), {"CVE-2026-0001"}, {}), "urgent")

    def test_critique_corrigeable(self):
        self.assertEqual(triage.niveau(faille("critique"), set(), {}), "urgent")

    def test_critique_sans_correctif_a_suivre(self):
        self.assertEqual(triage.niveau(faille("critique", ""), set(), {"CVE-2026-0001": 0.9}), "à suivre")

    def test_epss_au_seuil(self):
        self.assertEqual(triage.niveau(faille(), set(), {"CVE-2026-0001": 0.10}), "urgent")
        self.assertEqual(triage.niveau(faille(), set(), {"CVE-2026-0001": 0.09}), "à suivre")

    def test_haute_corrigeable_a_planifier(self):
        self.assertEqual(triage.niveau(faille("haute"), set(), {}), "à planifier")


class Lecture(unittest.TestCase):
    def test_osv_relie_le_ghsa_a_sa_cve_et_au_bon_correctif(self):
        lues = triage.lire_osv({"results": [{"packages": [{
            "package": {"name": "a:b", "version": "1.0", "ecosystem": "Maven"},
            "groups": [{"ids": ["GHSA-x"], "aliases": ["CVE-2026-0002", "GHSA-x"], "max_severity": "9.8"}],
            "vulnerabilities": [{"id": "GHSA-x", "affected": [
                {"package": {"name": "a:b"}, "ranges": [{"type": "ECOSYSTEM", "events": [
                    {"introduced": "0"}, {"fixed": "1.1"}]}]},
                {"package": {"name": "a:autre"}, "ranges": [{"type": "ECOSYSTEM", "events": [{"fixed": "9"}]}]},
            ]}],
        }]}]})
        self.assertEqual(lues, {
            Faille("GHSA-x", ("CVE-2026-0002",), "a:b", "1.0", "1.1", "critique", "dépendances")})

    def test_rapports_vides(self):
        self.assertEqual(triage.lire_osv({"results": None}), set())
        self.assertEqual(triage.lire_trivy({"Results": [{"Target": "debian"}]}), set())

    def test_score_absent(self):
        self.assertEqual(triage.gravite_cvss(""), "inconnue")


class Rapport(unittest.TestCase):
    def test_discret_ne_nomme_rien(self):
        texte, urgences = triage.rapport({faille("critique")}, set(), {}, discret=True)
        self.assertEqual(urgences, 1)
        self.assertNotIn("CVE-", texte)
        self.assertNotIn("lib", texte)

    def test_detail_des_urgences(self):
        texte, _ = triage.rapport({faille("critique")}, set(), {"CVE-2026-0001": 0.25})
        self.assertIn("| CVE-2026-0001 | lib | 1.0 | 2.0 | critique | 25.0% | non | test |", texte)


if __name__ == "__main__":
    unittest.main()
