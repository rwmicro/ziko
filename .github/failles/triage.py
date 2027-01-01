#!/usr/bin/env python3
"""Trie les failles trouvées par OSV-Scanner et Trivy selon leur urgence réelle.

Un scan d'image remonte des centaines de failles, presque toutes sans correctif et jamais exploitées.
Le score de gravité (CVSS) ne suffit donc pas ; on le croise avec deux sources publiques :
  - KEV (CISA) : les failles déjà exploitées dans de vraies attaques ;
  - EPSS (FIRST) : la probabilité qu'une faille soit exploitée dans les 30 jours.

  urgent      exploitée (KEV), ou corrigeable et (critique ou EPSS >= 10 %)
  à planifier corrigeable et de gravité haute
  à suivre    tout le reste, notamment ce qui n'a pas encore de correctif

Code de sortie : 0 rien d'urgent, 1 au moins une urgence, 2 tri impossible (rapport ou source illisible).
Seuls les identifiants publics des failles (CVE-...) sont envoyés à FIRST.

  python3 triage.py --osv osv.json --trivy trivy.json [--discret]
"""

import argparse
import json
import re
import sys
import time
import urllib.request
from dataclasses import dataclass

KEV_URL = "https://www.cisa.gov/sites/default/files/feeds/known_exploited_vulnerabilities.json"
EPSS_URL = "https://api.first.org/data/v1/epss?cve="
EPSS_URGENT = 0.10
GRAVITES = ("inconnue", "basse", "moyenne", "haute", "critique")
TRIVY_GRAVITES = {"LOW": "basse", "MEDIUM": "moyenne", "HIGH": "haute", "CRITICAL": "critique"}
NIVEAUX = ("urgent", "à planifier", "à suivre")
CVE = re.compile(r"CVE-\d{4}-\d{4,}")


@dataclass(frozen=True)
class Faille:
    id: str
    cves: tuple
    paquet: str
    version: str
    correctif: str
    gravite: str
    origine: str


def gravite_cvss(score):
    """Gravité d'un score CVSS ; OSV laisse le champ vide quand il n'y a pas de score."""
    try:
        valeur = float(score)
    except (TypeError, ValueError):
        return "inconnue"
    if valeur >= 9:
        return "critique"
    if valeur >= 7:
        return "haute"
    return "moyenne" if valeur >= 4 else "basse"


def cves(ids):
    return tuple(sorted({i for i in ids if CVE.fullmatch(i)}))


def correctifs_osv(vulnerabilites, ids, paquet):
    return sorted({
        evenement["fixed"]
        for vuln in vulnerabilites if vuln["id"] in ids
        for touche in vuln.get("affected", []) if touche.get("package", {}).get("name") == paquet
        for plage in touche.get("ranges", []) if plage.get("type") != "GIT"
        for evenement in plage.get("events", []) if "fixed" in evenement
    })


def lire_osv(rapport):
    failles = set()
    for resultat in rapport.get("results") or []:
        for entree in resultat.get("packages") or []:
            paquet = entree["package"]
            # Un groupe = une même faille connue sous plusieurs identifiants.
            for groupe in entree.get("groups") or []:
                ids = groupe["ids"]
                failles.add(Faille(
                    id=ids[0],
                    cves=cves([*ids, *(groupe.get("aliases") or [])]),
                    paquet=paquet["name"],
                    version=paquet.get("version", ""),
                    correctif=", ".join(correctifs_osv(entree.get("vulnerabilities") or [], ids, paquet["name"])),
                    gravite=gravite_cvss(groupe.get("max_severity")),
                    origine="dépendances",
                ))
    return failles


def lire_trivy(rapport):
    return {
        Faille(
            id=vuln["VulnerabilityID"],
            cves=cves([vuln["VulnerabilityID"]]),
            paquet=vuln["PkgName"],
            version=vuln.get("InstalledVersion", ""),
            correctif=vuln.get("FixedVersion", ""),
            gravite=TRIVY_GRAVITES.get(vuln.get("Severity"), "inconnue"),
            origine="image des sous-titres",
        )
        for resultat in rapport.get("Results") or []
        for vuln in resultat.get("Vulnerabilities") or []
    }


def niveau(faille, kev, epss):
    if any(cve in kev for cve in faille.cves):
        return "urgent"
    if not faille.correctif:
        return "à suivre"
    if faille.gravite == "critique" or score_epss(faille, epss) >= EPSS_URGENT:
        return "urgent"
    return "à planifier" if faille.gravite == "haute" else "à suivre"


def score_epss(faille, epss):
    return max((epss.get(cve, 0.0) for cve in faille.cves), default=0.0)


def telecharger(url, essais=4):
    for essai in range(essais):
        try:
            requete = urllib.request.Request(url, headers={"User-Agent": "triage-failles"})
            with urllib.request.urlopen(requete, timeout=60) as reponse:
                return json.load(reponse)
        except (OSError, ValueError):
            if essai == essais - 1:
                raise
            time.sleep(5 * 2**essai)


def charger_kev():
    return {v["cveID"] for v in telecharger(KEV_URL)["vulnerabilities"]}


def charger_epss(liste):
    scores = {}
    for debut in range(0, len(liste), 100):  # 100 = maximum par page de l'API
        page = telecharger(EPSS_URL + ",".join(liste[debut:debut + 100]))
        scores.update({ligne["cve"]: float(ligne["epss"]) for ligne in page["data"]})
    return scores


def rapport(failles, kev, epss, discret=False):
    """Le rapport en Markdown et le nombre d'urgences."""
    classees = {n: [] for n in NIVEAUX}
    for faille in failles:
        classees[niveau(faille, kev, epss)].append(faille)
    lignes = ["## Failles par urgence", "", "| Niveau | Nombre |", "|---|---|"]
    lignes += [f"| {n} | {len(classees[n])} |" for n in NIVEAUX]
    if discret:
        lignes += ["", "Dépôt public : le détail n'est pas affiché. Pour le voir, lancer le tri sur son poste"
                       " (voir CONTRIBUTING.md)."]
        return "\n".join(lignes), len(classees["urgent"])
    for n in NIVEAUX[:2]:
        if not classees[n]:
            continue
        lignes += ["", f"### {n.capitalize()}", "",
                   "| Faille | Paquet | Installée | Corrigée dans | Gravité | EPSS | Exploitée | Où |",
                   "|---|---|---|---|---|---|---|---|"]
        for f in sorted(classees[n], key=lambda f: (
                -any(c in kev for c in f.cves), -score_epss(f, epss), -GRAVITES.index(f.gravite), f.paquet, f.id)):
            lignes.append(
                f"| {' '.join(dict.fromkeys([f.id, *f.cves]))} | {f.paquet} | {f.version} | {f.correctif or 'aucun'}"
                f" | {f.gravite} | {score_epss(f, epss):.1%} | {'oui' if any(c in kev for c in f.cves) else 'non'}"
                f" | {f.origine} |")
    return "\n".join(lignes), len(classees["urgent"])


def main():
    options = argparse.ArgumentParser(description="Trie les failles par urgence réelle.")
    options.add_argument("--osv", help="rapport JSON d'OSV-Scanner")
    options.add_argument("--trivy", help="rapport JSON de Trivy")
    options.add_argument("--discret", action="store_true", help="n'affiche que les nombres")
    choix = options.parse_args()
    if not (choix.osv or choix.trivy):
        options.error("au moins un rapport est nécessaire")
    try:
        failles = set()
        for chemin, cle, lire in ((choix.osv, "results", lire_osv), (choix.trivy, "Results", lire_trivy)):
            if chemin:
                with open(chemin, encoding="utf-8") as fichier:
                    contenu = json.load(fichier)
                if cle not in contenu:  # un scan raté ne doit pas passer pour « aucune faille »
                    raise ValueError(f"{chemin} n'est pas un rapport attendu")
                failles |= lire(contenu)
        kev = charger_kev()
        epss = charger_epss(sorted({cve for f in failles for cve in f.cves}))
    except (OSError, ValueError, KeyError) as erreur:
        print(f"Tri impossible : {erreur}", file=sys.stderr)
        return 2
    texte, urgences = rapport(failles, kev, epss, choix.discret)
    print(texte)
    return 1 if urgences else 0


if __name__ == "__main__":
    sys.exit(main())
