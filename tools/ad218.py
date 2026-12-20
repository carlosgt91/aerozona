#!/usr/bin/env python3
"""Extract AD 2.18 (ATS communication facilities) from ENAIRE's AIP into a CSV asset.

ENAIRE publishes aerodrome frequencies in full only in the AD 2 PDF of each aerodrome;
the airspace service gives at most one per zone, and some (LEZG) none. This runs on a
desktop, once per AIRAC cycle, and writes app/src/main/assets/ad218.csv, which the plugin
reads offline.

    python3 tools/ad218.py --cache ~/dev/aip-cache [--only LEZG,LEMD]

Needs pypdf. Source: ENAIRE, holder of the rights to this data (servAIS terms).
"""
import argparse
import csv
import io
import os
import re
import sys
import time
import urllib.request

BASE = "https://aip.enaire.es/AIP/"
INDEX = BASE + "AIP-es.html"
UA = {"User-Agent": "AeroZona-AD218/1.1"}


def fetch(url):
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60) as r:
        return r.read()


def aerodromes():
    html = fetch(INDEX).decode("utf-8", "replace")
    # One folder per aerodrome, or two sharing a document (LEPA_LESJ, LECU_LEVS).
    return sorted(set(re.findall(
        r"contenido_AIP/AD/AD2/([A-Z]{4}(?:_[A-Z]{4})*)/LE_AD_2_\1_(?:en|es)\.pdf", html)))


def section(pdf_bytes, icao):
    from pypdf import PdfReader
    reader = PdfReader(io.BytesIO(pdf_bytes))
    collected_text = []
    found_start = False
    for page in reader.pages:
        t = page.extract_text(extraction_mode="layout") or ""
        collected_text.append(t)
        if not found_start:
            if re.search(r"(?:(?:[A-Z0-9/]+\s+AD\s+2\.\d+|18\.)[^\n]*?)?COMMUNICATION\s+FACILITIES", t, re.I):
                found_start = True
        else:
            if re.search(r"(?:[A-Z0-9/]+\s+AD\s+2\.\d+|19\.\s+[A-Z])", t):
                break
    text = "\n".join(collected_text)

    start = re.search(r"(?:(?:[A-Z0-9/]+\s+AD\s+2\.\d+|18\.)[^\n]*?)?COMMUNICATION\s+FACILITIES[^\n]*\n", text, re.I)
    if not start:
        return None, ""
    end = re.search(r"(?:[A-Z0-9/]+\s+AD\s+2\.\d+|19\.\s+[A-Z])", text[start.end():])
    body = text[start.end():start.end() + end.start()] if end else text[start.end():]

    airac = re.search(r"AIRAC\s+AMDT\s+(\d{2}/\d{2})", text)
    if not airac:
        airac = re.search(r"AMDT\s+(\d{2,3}/\d{2})", text)
    return body, airac.group(1) if airac else ""


NOISE = re.compile(r"^\s*(AIS-ESPA|AIP\b|ESPAÑA\b|SPAIN\b|WEF |AD 2-[A-Z]{4}-\d+)|AIRAC AMDT")


def tokens(line):
    """(start column, text) for each run separated by two or more spaces."""
    return [(m.start(), m.group(0).strip()) for m in re.finditer(r"\S+(?: \S+)*", line)]


def column(pos, starts):
    for i in range(len(starts)):
        left = (starts[i - 1] + starts[i]) / 2 if i > 0 else starts[i] - 10
        right = (starts[i] + starts[i + 1]) / 2 if i < len(starts) - 1 else 9999
        if left <= pos < right:
            return i
    return 0


def row(icao, service, callsign, freq, unit, hours, remarks):
    u = "C" if unit == "C" else ("kHz" if unit == "kHz" else "MHz")
    return {
        "icao": icao,
        "service": service.strip(),
        "callsign": re.sub(r"\s+", " ", callsign).strip(),
        "freq": freq,
        "unit": u,
        "hours": hours.strip(),
        "remarks": re.sub(r"\s+", " ", remarks).strip()[:160]
    }


def min_pos(ln, *words):
    positions = [ln.find(w) for w in words if ln.find(w) != -1]
    return min(positions) if positions else -1


def find_row_starts(ln):
    if not (("FREQ" in ln or "(MHz)" in ln) and ("Call sign" in ln or "Distintivo" in ln or "Service" in ln or "Servicio" in ln)):
        return None
    s_pos = min_pos(ln, "Servicio", "Service")
    cs_pos = min_pos(ln, "Distintivo", "Call sign")
    fr_pos = min_pos(ln, "FREQ", "(MHz)", "Frecuencia")
    hr_pos = min_pos(ln, "HR", "Horas", "Horario")
    rem_pos = min_pos(ln, "Observaciones", "Remarks")

    if hr_pos == -1:
        hr_pos = fr_pos + 18 if fr_pos != -1 else 88
    if fr_pos == -1:
        fr_pos = cs_pos + 35
    if rem_pos == -1:
        rem_pos = hr_pos + 25

    return [
        s_pos if s_pos != -1 else 0,
        cs_pos if cs_pos != -1 else 30,
        fr_pos,
        hr_pos,
        rem_pos
    ]


def parse_rows(icao, lines):
    """The usual table: one line per frequency under Service/Call sign/FREQ/HR/Remarks."""
    out, starts = [], None
    service = callsign = ""
    cur = None
    fn_defs = {}
    for ln in lines:
        if NOISE.search(ln):
            continue
        st = find_row_starts(ln)
        if st:
            starts = st
            continue
        if starts is None or not ln.strip():
            continue
        cells = ["", "", "", "", ""]
        for pos, t in tokens(ln):
            c = column(pos, starts)
            cells[c] = (cells[c] + " " + t).strip()

        f = re.search(r"\b(\d{3,5}\.\d{2,3})\s*(C|MHz|kHz)?\b", cells[2])

        if cells[0]:
            if cells[0].startswith("("):
                # Continuation of service (e.g. (ASR/PAR))
                service = (service + " " + cells[0]).strip()
                if cur is not None and not cur["service"].endswith(cells[0]):
                    cur["service"] = (cur["service"] + " " + cells[0]).strip()
            elif cells[0] in ("-", "—") and service:
                pass
            else:
                # New service
                service = cells[0]
                callsign = ""
                if not f:
                    cur = None

        if cells[1]:
            if cells[1] in ("-", "—"):
                if not callsign:
                    callsign = "-"
            else:
                if not callsign or callsign == "-":
                    callsign = cells[1]
                elif not callsign.endswith(cells[1]):
                    callsign = (callsign + " " + cells[1]).strip()
                if cur is not None and cur["service"] == service and not cur["callsign"].endswith(cells[1]):
                    cur["callsign"] = (cur["callsign"] + " " + cells[1]).strip()

        if f:
            eff_service = service if service else "-"
            eff_callsign = callsign if callsign else "-"
            cur = row(icao, eff_service, eff_callsign, f.group(1), f.group(2) or "MHz", cells[3], cells[4])
            out.append(cur)
        elif cur is not None:
            if cells[2] in ("C", "MHz", "kHz"):
                cur["unit"] = cells[2]
            if cells[3]:
                cur["hours"] = (cur["hours"] + " " + cells[3]).strip()
            if cells[4]:
                cur["remarks"] = (cur["remarks"] + " " + cells[4]).strip()[:160]

    # Collect footnote definitions from remarks
    for r in out:
        m = re.search(r"(\(\d+\)\s+[A-Za-z0-9].*)", r["remarks"])
        if m:
            tag = re.match(r"(\(\d+\))", m.group(1)).group(1)
            if tag not in fn_defs or len(m.group(1)) > len(fn_defs[tag]):
                fn_defs[tag] = m.group(1)

    # Propagate footnotes to rows marked with that footnote
    for r in out:
        for tag, text in fn_defs.items():
            if tag in r["hours"] or tag in r["remarks"]:
                if text not in r["remarks"]:
                    if r["remarks"] and r["remarks"] != "-":
                        r["remarks"] = (r["remarks"] + " " + text).strip()[:160]
                    else:
                        r["remarks"] = text[:160]

    return out


def smart_pair_remarks(freqs, hours, raw_remarks):
    n = len(freqs)
    if n == 0:
        return []
    if n == 1:
        return [" ".join(r for r in raw_remarks if r).strip()[:160]]
    cleaned_r = []
    for r in raw_remarks:
        r = r.strip()
        if not r or r.startswith(("AIS-ESPA", "AIP", "ESPAÑA", "SPAIN", "WEF", "AIRAC", "AD 2-")):
            continue
        cleaned_r.append(r)
    res = [""] * n
    used_rem = set()
    # 1. Match EMERG
    for i, (f, u) in enumerate(freqs):
        if f in ("121.500", "243.000"):
            for j, r in enumerate(cleaned_r):
                if j not in used_rem and "EMERG" in r.upper():
                    res[i] = r
                    used_rem.add(j)
                    break
    # 2. Match (1) / (2) cross references
    for i, (f, u) in enumerate(freqs):
        h = hours[i] if i < len(hours) else ""
        for tag in ["(1)", "(2)", "(3)"]:
            if tag in h and not res[i]:
                for j, r in enumerate(cleaned_r):
                    if j not in used_rem and tag in r:
                        res[i] = r
                        used_rem.add(j)
                        break
    # 3. Match GMC
    for i, (f, u) in enumerate(freqs):
        if not res[i]:
            val = float(f)
            if (121.6 <= val <= 121.95) or val == 133.280:
                for j, r in enumerate(cleaned_r):
                    if j not in used_rem and "GMC" in r.upper():
                        rem_text = r
                        used_rem.add(j)
                        if j + 1 < len(cleaned_r) and cleaned_r[j + 1] in ("Reserve", "MIL") and (j + 1) not in used_rem:
                            rem_text += " " + cleaned_r[j + 1]
                            used_rem.add(j + 1)
                        res[i] = rem_text
                        break
    # 4. Match MIL
    for i, (f, u) in enumerate(freqs):
        if not res[i]:
            val = float(f)
            if val > 200.0 or val in (122.100, 137.525, 139.300):
                for j, r in enumerate(cleaned_r):
                    if j not in used_rem and "MIL" in r.upper():
                        res[i] = r
                        used_rem.add(j)
                        break
    # 5. Match BACKUP / BACK-UP
    for i, (f, u) in enumerate(freqs):
        if not res[i]:
            for j, r in enumerate(cleaned_r):
                if j not in used_rem and ("BACKUP" in r.upper() or "BACK-UP" in r.upper()):
                    res[i] = r
                    used_rem.add(j)
                    break
    # 6. Match Secondary
    for i, (f, u) in enumerate(freqs):
        if not res[i] and i > 0:
            for j, r in enumerate(cleaned_r):
                if j not in used_rem and "SECONDARY" in r.upper():
                    res[i] = r
                    used_rem.add(j)
                    break
    # 7. Remaining remarks in order
    rem_iter = [r for j, r in enumerate(cleaned_r) if j not in used_rem]
    r_idx = 0
    for i in range(n):
        if not res[i] and r_idx < len(rem_iter):
            if i == 0 and n > 1 and len(rem_iter) < n:
                continue
            res[i] = rem_iter[r_idx]
            r_idx += 1
    return res


def parse_columns(icao, lines):
    """The transposed table of small aerodromes: rows 1-5, one column per service."""
    part = 0
    starts = None
    body_starts = None
    cols = {}
    hours_lines = {}
    remarks_lines = {}
    for ln in lines:
        if NOISE.search(ln):
            continue
        m = re.match(r"^\s*([1-5])\s{2,}(Service|Call sign|FREQ|HR|Remarks)\b", ln)
        if m:
            part = int(m.group(1))
            rest = ln[m.end():]
            if part == 1:
                col_toks = tokens(rest)
                starts = [m.end() + pos for pos, _ in col_toks]
                cols = {i: {"service": t, "callsign": "", "freq": []} for i, (_, t) in enumerate(col_toks)}
                hours_lines = {i: [] for i in cols}
                remarks_lines = {i: [] for i in cols}
                continue
            elif part == 3:
                toks_rest = tokens(rest)
                if len(toks_rest) == len(starts):
                    body_starts = [m.end() + pos for pos, _ in toks_rest]
                else:
                    body_starts = starts
            ln = " " * m.end() + rest
        if starts is None or part < 2:
            continue
        cur_starts = body_starts if (part >= 3 and body_starts) else starts
        toks = tokens(ln)
        if not toks:
            continue
        col_toks = {}
        for pos, t in toks:
            c = column(pos, cur_starts)
            col_toks[c] = (col_toks.get(c, "") + " " + t).strip()
        if part == 2:
            for c, t in col_toks.items():
                cols[c]["callsign"] = (cols[c]["callsign"] + " " + t).strip()
        elif part == 3:
            for c, t in col_toks.items():
                for sub in t.split():
                    f = re.match(r"^(\d{3,5}\.\d{2,3})\s*(C|MHz|kHz)?\.?$", sub)
                    if f:
                        cols[c]["freq"].append([f.group(1), f.group(2) or "MHz"])
                    elif sub.rstrip(".") in ("C", "MHz", "kHz") and cols[c]["freq"]:
                        cols[c]["freq"][-1][1] = sub.rstrip(".")
        elif part == 4:
            for c in cols:
                if c in col_toks:
                    hours_lines[c].append(col_toks[c])
        elif part == 5:
            for c in cols:
                if c in col_toks:
                    remarks_lines[c].append(col_toks[c])
    out = []
    for c in sorted(cols):
        freqs = cols[c]["freq"]
        h_list = hours_lines[c]
        r_list = smart_pair_remarks(freqs, h_list, remarks_lines[c])
        for k, (fr, un) in enumerate(freqs):
            h = h_list[k] if k < len(h_list) else (h_list[0] if h_list else "")
            rem = r_list[k] if k < len(r_list) else ""
            out.append(row(icao, cols[c]["service"], cols[c]["callsign"], fr, un, h, rem))
    return out


def parse(icao, body):
    lines = body.splitlines()
    if any(re.match(r"^\s*1\s{2,}Service\b", ln) for ln in lines):
        return parse_columns(icao, lines)
    return parse_rows(icao, lines)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--cache", required=True, help="where the PDFs are kept")
    ap.add_argument("--only", default="")
    ap.add_argument("--out", default=os.path.join(os.path.dirname(__file__), "..", "app",
                                                  "src", "main", "assets", "ad218.csv"))
    a = ap.parse_args()
    cache_dir = os.path.expanduser(a.cache)
    os.makedirs(cache_dir, exist_ok=True)
    all_folders = aerodromes()
    if a.only:
        req = set(a.only.split(","))
        folders = [f for f in all_folders if f in req or any(x in req for x in f.split("_"))]
        if not folders:
            folders = list(req)
    else:
        req = set()
        folders = all_folders

    all_rows, airacs, empty = [], set(), []
    jobs = []
    for folder in folders:
        path = os.path.join(cache_dir, "LE_AD_2_%s_en.pdf" % folder)
        if not os.path.exists(path) or os.path.getsize(path) < 1000:
            data = fetch("%scontenido_AIP/AD/AD2/%s/LE_AD_2_%s_en.pdf" % (BASE, folder, folder))
            with open(path, "wb") as f:
                f.write(data)
            time.sleep(0.3)
        for icao in folder.split("_"):
            if not req or icao in req:
                jobs.append((icao, path))

    for icao, path in jobs:
        with open(path, "rb") as f:
            body, airac = section(f.read(), icao)
        rows = parse(icao, body) if body else []
        if not rows:
            empty.append(icao)
        if airac:
            airacs.add(airac)
        all_rows.extend(rows)
        print("%s %3d %s" % (icao, len(rows), airac), file=sys.stderr)

    airac_cycles = [c for c in airacs if re.match(r"^\d{2}/\d{2}$", c)]
    # By year, then cycle: "01/27" is newer than "10/26", which a plain max() gets wrong.
    def cycle_key(c):
        n, y = c.split("/")
        return (int(y), int(n))
    effective_airac = (max(airac_cycles, key=cycle_key) if airac_cycles
                       else (sorted(airacs)[-1] if airacs else "unknown"))

    with open(a.out, "w", newline="", encoding="utf-8") as f:
        f.write("# ENAIRE AIP AD 2.18, AIRAC %s. Fuente: ENAIRE, titular de los derechos.\n"
                % effective_airac)
        w = csv.DictWriter(f, fieldnames=["icao", "service", "callsign", "freq", "unit",
                                          "hours", "remarks"])
        w.writeheader()
        w.writerows(all_rows)
    print("%d rows, %d aerodromes, none for: %s" % (len(all_rows), len(jobs) - len(empty),
                                                   ",".join(empty)), file=sys.stderr)


if __name__ == "__main__":
    main()
