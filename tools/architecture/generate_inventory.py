#!/usr/bin/env python3
"""Generate evidence-based CIP architecture artifacts using Python stdlib only.

The analyzer reports Java package declarations and static internal import declarations.
It does not claim to discover runtime calls, Spring bean wiring, or database flows.
"""
from __future__ import annotations
from collections import Counter, defaultdict
from pathlib import Path
import argparse, html, json, re, sys

BASE_PACKAGE = "com.chessplatform.cip"
SOURCE_SUFFIXES = {".ts", ".tsx", ".js", ".jsx", ".css"}

def read(path: Path) -> str:
    return path.read_text(encoding="utf-8", errors="replace")

def package_of(source: str) -> str:
    m = re.search(r"(?m)^\s*package\s+" + re.escape(BASE_PACKAGE) + r"(?:\.([\w.]+))?\s*;", source)
    return m.group(1).split(".")[0] if m and m.group(1) else "root"

def class_name(source: str, fallback: str) -> str:
    m = re.search(r"\b(?:class|interface|enum|record)\s+(\w+)", source)
    return m.group(1) if m else fallback

def analyze(root: Path) -> dict:
    java_root = root / "backend/src/main/java"
    if not java_root.is_dir():
        raise ValueError(f"Java source root not found: {java_root}")
    java_files = sorted(java_root.rglob("*.java"))
    package_counts: Counter[str] = Counter()
    edges: Counter[tuple[str, str]] = Counter()
    controllers, advice, config_classes = [], [], []
    files_by_package: dict[str, list[str]] = defaultdict(list)
    import_declarations = 0
    for path in java_files:
        source = read(path)
        source_pkg = package_of(source)
        package_counts[source_pkg] += 1
        files_by_package[source_pkg].append(path.relative_to(root).as_posix())
        simple = class_name(source, path.stem)
        if "@RestControllerAdvice" in source or "@ControllerAdvice" in source:
            advice.append(simple)
        if re.search(r"@(?:RestController|Controller)\b", source):
            controllers.append(simple)
        if re.search(r"@(?:Configuration|SpringBootApplication)\b", source):
            config_classes.append(simple)
        for imported in re.findall(r"(?m)^\s*import\s+(?:static\s+)?" + re.escape(BASE_PACKAGE) + r"\.([\w.]+)\s*;", source):
            target_pkg = imported.split(".")[0]
            if target_pkg != source_pkg:
                edges[(source_pkg, target_pkg)] += 1
                import_declarations += 1
    test_root = root / "backend/src/test/java"
    test_files = sorted(test_root.rglob("*.java")) if test_root.exists() else []
    frontend_root = root / "frontend/src"
    frontend_files = sorted(p for p in frontend_root.rglob("*") if p.is_file() and p.suffix in SOURCE_SUFFIXES) if frontend_root.exists() else []
    return {
        "schema_version": 1,
        "project": root.name,
        "evidence_scope": "Static source inspection of Java package declarations, imports, annotations, and file paths.",
        "limitations": [
            "Import edges count source-level import declarations, not runtime calls or dependency-injection wiring.",
            "A missing edge does not prove the absence of a runtime dependency.",
            "Database, HTTP, and process interactions are not inferred unless represented by analyzed Java imports."
        ],
        "counts": {
            "production_java_files": len(java_files),
            "test_java_files": len(test_files),
            "frontend_source_files": len(frontend_files),
            "internal_import_declarations": import_declarations,
            "package_count": len(package_counts)
        },
        "java_files_by_package": dict(sorted(package_counts.items())),
        "files_by_package": {k: sorted(v) for k, v in sorted(files_by_package.items())},
        "internal_imports": [
            {"source": a, "target": b, "declarations": n}
            for (a, b), n in sorted(edges.items())
        ],
        "rest_controllers": sorted(set(controllers)),
        "controller_advice": sorted(set(advice)),
        "configuration_classes": sorted(set(config_classes)),
        "test_files": [p.relative_to(root).as_posix() for p in test_files],
        "frontend_source_files_list": [p.relative_to(root).as_posix() for p in frontend_files]
    }

def render_mermaid(data: dict) -> str:
    lines = ["flowchart LR", '  subgraph CIP["CIP · Java packages"]']
    for pkg, count in data["java_files_by_package"].items():
        safe = re.sub(r"\W", "_", pkg)
        lines.append(f'    {safe}["{pkg} · {count} Java"]')
    lines.append("  end")
    for edge in data["internal_imports"]:
        a, b = (re.sub(r"\W", "_", edge[k]) for k in ("source", "target"))
        lines.append(f'  {a} -->|{edge["declarations"]} import declarations| {b}')
    lines.append('  note["Static imports only · not runtime call graph"]')
    return "\n".join(lines) + "\n"

def render_svg(data: dict) -> str:
    packages = list(data["java_files_by_package"].items())
    n = max(1, len(packages)); cols = 3; rows = (n + cols - 1) // cols
    cw, ch, margin = 260, 112, 38
    width, height = margin*2 + cols*cw, 150 + rows*ch + 80
    positions = {p: (margin + (i%cols)*cw, 145 + (i//cols)*ch) for i,(p,_) in enumerate(packages)}
    parts = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" viewBox="0 0 {width} {height}">',
             '<rect width="100%" height="100%" fill="#0b1220"/>',
             '<text x="38" y="48" fill="#f8fafc" font-family="Arial,sans-serif" font-size="25" font-weight="700">Chess Intelligence Platform · Architecture</text>',
             '<text x="38" y="78" fill="#94a3b8" font-family="Arial,sans-serif" font-size="13">Static Java package/import analysis · generated from source</text>']
    # Draw edges first so they sit behind nodes.
    for edge in data["internal_imports"]:
        a,b=edge["source"],edge["target"]
        if a not in positions or b not in positions: continue
        x1,y1=positions[a]; x2,y2=positions[b]
        parts.append(f'<path d="M {x1+cw/2} {y1+72} Q {(x1+x2+cw)/2} {(y1+y2+72)/2-12} {x2+cw/2} {y2+72}" fill="none" stroke="#64748b" stroke-width="2" opacity=".85"/>')
        parts.append(f'<text x="{(x1+x2+cw)/2}" y="{(y1+y2+144)/2-12}" fill="#cbd5e1" font-family="Arial,sans-serif" font-size="11" text-anchor="middle">{edge["declarations"]}</text>')
    for pkg,count in packages:
        x,y=positions[pkg]
        parts.append(f'<rect x="{x}" y="{y}" width="{cw-18}" height="76" rx="12" fill="#172554" stroke="#60a5fa" stroke-width="1.5"/>')
        parts.append(f'<text x="{x+16}" y="{y+31}" fill="#eff6ff" font-family="Arial,sans-serif" font-size="17" font-weight="700">{html.escape(pkg)}</text>')
        parts.append(f'<text x="{x+16}" y="{y+55}" fill="#bfdbfe" font-family="Arial,sans-serif" font-size="13">{count} Java source files</text>')
    y=height-38
    c=data["counts"]
    footer=f'{c["production_java_files"]} production Java  ·  {c["test_java_files"]} test Java  ·  {c["frontend_source_files"]} frontend source'
    parts.append(f'<text x="38" y="{y}" fill="#94a3b8" font-family="Arial,sans-serif" font-size="12">{footer}</text>')
    parts.append('</svg>')
    return "\n".join(parts)+"\n"

def main() -> int:
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("repository", type=Path)
    parser.add_argument("--output", type=Path, default=None)
    args=parser.parse_args()
    root=args.repository.resolve(); out=(args.output or root/"generated-architecture").resolve()
    try: data=analyze(root)
    except ValueError as exc: print(str(exc),file=sys.stderr); return 2
    out.mkdir(parents=True,exist_ok=True)
    (out/"cip-architecture-inventory.json").write_text(json.dumps(data,indent=2,ensure_ascii=False)+"\n",encoding="utf-8")
    (out/"cip-architecture.mmd").write_text(render_mermaid(data),encoding="utf-8")
    (out/"cip-architecture.svg").write_text(render_svg(data),encoding="utf-8")
    c=data["counts"]
    print(f"Generated: {c['production_java_files']} production Java, {c['test_java_files']} test Java, {c['frontend_source_files']} frontend files, {len(data['internal_imports'])} package dependency edges")
    print(f"Output: {out}")
    return 0

if __name__ == "__main__": raise SystemExit(main())
