#!/usr/bin/env python3
"""Génère index.html, la vue interactive du canvas, à partir de canvas.json.

Le canvas exporté (canvas.json) reste la source des éléments visuels.
Cinq couches facultatives l'enrichissent sans être écrasées par un nouvel export :

  layout.json       origines et couleurs des pages dans le monde unique
  status.json       état vivant : jalon, blocages, prochaines actions, journal
  annotations.json  statuts posés sur les éléments (fait, en cours, bloqué…)
  overrides.json    liens locaux, pages et éléments ajoutés à la main
  edits.json        modifications faites dans le mode Édition du canvas

Usage : python3 design/canvas/build.py
La page s'ouvre directement dans un navigateur, sans serveur.
"""
import base64
import copy
import hashlib
import json
import pathlib
import re
import subprocess

HERE = pathlib.Path(__file__).resolve().parent
REPO = HERE.parent.parent

TEMPLATE = r"""<!doctype html>
<html lang="fr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Canvas Ziko</title>
<style>
:root{
  --bg:#f4f1ea; --paper:#fffdf8; --ink:#2a1f1a; --mid:#6e6259; --soft:#9a8f84;
  --line:#d8d0c2; --accent:#c8381a; --shadow:0 12px 40px rgba(42,31,26,.14);
}
*{box-sizing:border-box}
html,body{margin:0;height:100%;overflow:hidden;background:var(--bg);color:var(--ink);
  font:15px/1.4 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
body{display:flex;flex-direction:column}
button,input{font:inherit}
button{cursor:pointer}
header{position:relative;z-index:30;flex:none;background:rgba(255,253,248,.94);
  border-bottom:1px solid var(--line);backdrop-filter:blur(14px)}
.bar{display:flex;gap:8px;align-items:center;padding:9px 14px;min-height:52px}
.brand{display:flex;align-items:center;gap:10px;min-width:0}
.brand h1{font-size:16px;margin:0;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.brand-dot{width:12px;height:12px;border-radius:50%;background:var(--accent);
  box-shadow:0 0 0 4px rgba(200,56,26,.12);flex:none}
#fresh{font-size:12px;color:var(--mid);background:#f2ece1;border:1px solid var(--line);
  padding:4px 10px;border-radius:999px;white-space:nowrap}
#fresh.stale{background:#fbe1ea;border-color:#e9b3c4;color:#8f173f}
.spacer{flex:1}
.icon{width:34px;height:34px;border-radius:10px;border:1px solid var(--line);background:#fff;
  color:var(--ink);display:grid;place-items:center;font-size:16px;line-height:1;flex:none}
.icon:hover{background:#f8f3ea}
.zoom{display:flex;gap:4px;align-items:center;margin-left:4px}
.zoom button{width:32px;height:32px;border-radius:9px;border:1px solid var(--line);background:#fff;
  color:var(--ink);display:grid;place-items:center;font-size:15px;line-height:1}
.zoom button:hover{background:#f8f3ea}
#tabs{display:flex;gap:6px;padding:0 14px 9px;overflow-x:auto;scrollbar-width:none}
#tabs::-webkit-scrollbar{display:none}
.tab{border:1px solid var(--line);background:#fff;border-radius:999px;padding:5px 12px;
  font-size:13px;white-space:nowrap;display:flex;align-items:center;gap:7px;color:var(--ink);flex:none}
.tab:hover{background:#f8f3ea}
.tab[aria-pressed=true]{background:var(--ink);color:#fff;border-color:var(--ink)}
.tab .dot{width:8px;height:8px;border-radius:50%;flex:none}
#vp{position:relative;flex:1;min-height:0;overflow:hidden;cursor:grab;touch-action:none;
  background-color:var(--bg);background-image:radial-gradient(rgba(110,98,89,.22) 1px,transparent 1px);
  background-size:40px 40px}
#vp.drag{cursor:grabbing}
#world{position:absolute;left:0;top:0;transform-origin:0 0;will-change:transform}
.el{position:absolute;z-index:1}
.container{border:1.5px solid var(--line);border-radius:14px;background:rgba(255,255,255,.55)}
.container>.ttl{position:absolute;top:-30px;left:4px;font-weight:700;font-size:18px;white-space:nowrap}
.shape{display:flex;align-items:center;padding:10px 14px;border:1.5px solid var(--line);overflow:hidden}
.shape .tx{width:100%}
.k-rounded{border-radius:12px}.k-pill{border-radius:999px}.k-ellipse{border-radius:50%}
.k-database{border-radius:50%/14px}
.text{white-space:normal}
.s-small{font-size:13px}.s-body{font-size:15px}.s-large{font-size:22px;font-weight:700}.s-title{font-size:34px;font-weight:800}
.text ul,.shape ul{margin:4px 0;padding-left:18px}
.imgwrap img{width:100%;height:100%;object-fit:contain;border-radius:6px;display:block}
.htmlwrap{border:1px solid var(--line);border-radius:12px;background:#fff;overflow:hidden}
.htmlwrap iframe{width:100%;height:100%;border:0;display:block;background:#fff}
.link{display:flex;align-items:center;gap:8px;padding:8px 14px;border:1.5px solid var(--line);
  border-radius:12px;background:#fff;color:var(--accent);font-weight:650;text-decoration:none;font-size:13px}
.link:hover{background:#fff5f0;border-color:#e9b3a6}
svg.lines{position:absolute;left:0;top:0;overflow:visible;pointer-events:none;z-index:2}

/* Pages : des îlots colorés dans un seul monde. */
.page-frame{position:absolute;z-index:0;border:2px solid;border-radius:26px;pointer-events:none}
.pf-label{position:absolute;top:auto;bottom:calc(100% + 8px);left:18px;border:0;border-radius:999px;
  padding:4px 12px;color:#fff;font-size:12px;font-weight:800;letter-spacing:.02em;
  pointer-events:auto;box-shadow:0 2px 6px rgba(0,0,0,.15);white-space:nowrap;
  transform-origin:left bottom}
.pf-label:hover{filter:brightness(1.08)}

/* Statuts. */
.el[data-status]{--sc:#999}
.el[data-status]::after{content:'';position:absolute;top:-6px;right:-6px;width:11px;height:11px;
  border-radius:50%;background:var(--sc);border:2px solid #fff;
  box-shadow:0 0 0 1px rgba(42,31,26,.18);z-index:5}
.el.imgwrap[data-status]::after,.el.htmlwrap[data-status]::after,.el.container[data-status]::after{
  content:attr(data-status-label);top:auto;left:8px;right:auto;bottom:8px;width:auto;height:auto;
  padding:2px 8px;border-radius:999px;font-size:10px;font-weight:800;line-height:1.5;color:#fff;
  background:var(--sc);border:0;box-shadow:0 1px 4px rgba(0,0,0,.2);white-space:nowrap}
.el.flash{outline:4px solid var(--accent);outline-offset:4px;border-radius:8px;z-index:8}

/* Niveaux de détail : à zoom arrière, seuls les titres et les grands chiffres restent nets. */
.el .tx,.el.text,.el.link,.el .ttl{transition:opacity .18s ease}
body[data-zoom="far"] .el:not(.key) .tx,
body[data-zoom="far"] .el.text:not(.key),
body[data-zoom="far"] .el.link,
body[data-zoom="far"] .el .ttl{opacity:.12}
body[data-zoom="mid"] .el:not(.key) .tx,
body[data-zoom="mid"] .el.text:not(.key){opacity:.62}

/* Panneau d'état. */
#hud{position:absolute;z-index:20;top:16px;left:16px;width:312px;max-height:calc(100% - 32px);
  overflow:auto;background:rgba(255,253,248,.96);border:1px solid var(--line);border-radius:18px;
  box-shadow:var(--shadow);padding:14px;backdrop-filter:blur(18px)}
#hud.closed{width:auto;padding:8px 10px}
#hud.closed .hud-body{display:none}
#hud::-webkit-scrollbar{width:8px}
#hud::-webkit-scrollbar-thumb{background:#d8d0c2;border-radius:99px}
.hud-head{display:flex;align-items:flex-start;gap:8px;justify-content:space-between}
.hud-head small{font-size:10px;text-transform:uppercase;letter-spacing:.12em;color:var(--mid);font-weight:800}
.hud-head h2{font-size:20px;line-height:1.1;margin:2px 0 0}
.hud-head button{border:1px solid var(--line);background:#fff;border-radius:9px;width:28px;height:28px;flex:none}
#hudDetail{margin:6px 0 0;color:var(--mid);font-size:12px}
.progress{height:9px;border-radius:999px;background:#eee7da;overflow:hidden;margin:11px 0 5px}
.progress span{display:block;height:100%;background:var(--accent);border-radius:999px;transition:width .4s}
.row{display:flex;justify-content:space-between;gap:8px;font-size:11px;color:var(--mid)}
#hud section{margin-top:14px}
#hud h3{font-size:10px;text-transform:uppercase;letter-spacing:.13em;color:var(--mid);margin:0;font-weight:800}
.hud-list{list-style:none;margin:6px 0 0;padding:0;display:grid;gap:6px}
.hud-list li{display:flex;gap:7px;align-items:flex-start;font-size:12px;line-height:1.35}
.li-dot{width:7px;height:7px;border-radius:50%;flex:none;margin-top:4px;background:var(--accent)}
.li-dot.blocked{background:#C81E5A}
.area{display:grid;gap:4px;margin:8px 0 0}
.area-top{display:flex;justify-content:space-between;font-size:11px;color:var(--mid)}
.area-bar{height:7px;background:#eee7da;border-radius:999px;overflow:hidden}
.area-bar span{display:block;height:100%;background:var(--accent);border-radius:999px}
#legend{display:flex;flex-wrap:wrap;gap:5px;margin-top:7px}
.leg{border:1px solid var(--line);background:#fff;border-radius:999px;padding:4px 8px;
  font-size:11px;display:flex;gap:5px;align-items:center;color:var(--ink)}
.leg b{font-weight:800;color:var(--mid)}
.leg .dot{width:7px;height:7px;border-radius:50%;flex:none}
.leg:hover{background:#f8f3ea}
.leg.active{background:var(--ink);color:#fff;border-color:var(--ink)}
.leg.active b{color:#fff}
#filterState{color:var(--accent);font-size:10px;margin-left:6px;text-transform:none;letter-spacing:0}
#resources{display:grid;gap:5px;margin-top:7px}
#resources a{color:var(--accent);font-size:12px;text-decoration:none;font-weight:650}
#resources a:hover{text-decoration:underline}

/* Mini-carte. */
#minimap{position:absolute;right:16px;bottom:16px;z-index:20;width:190px;height:132px;
  background:rgba(255,253,248,.94);border:1px solid var(--line);border-radius:14px;
  box-shadow:var(--shadow);padding:9px;cursor:crosshair}
#minimap svg{width:100%;height:100%;display:block}
.mm-label{position:absolute;left:11px;top:7px;font-size:9px;text-transform:uppercase;
  letter-spacing:.12em;color:var(--mid);font-weight:800;pointer-events:none}
#hint{position:absolute;left:50%;bottom:14px;transform:translateX(-50%);z-index:15;
  background:rgba(42,31,26,.78);color:#fff;padding:6px 12px;border-radius:999px;font-size:12px;
  pointer-events:none;transition:opacity .4s;white-space:nowrap}
#hint.hide{opacity:0}

/* Filtres de statut : le reste s'efface. */
body[data-filter] .el{opacity:.12;transition:opacity .2s}
body[data-filter="done"] .el[data-status="done"],
body[data-filter="current"] .el[data-status="current"],
body[data-filter="review"] .el[data-status="review"],
body[data-filter="later"] .el[data-status="later"],
body[data-filter="blocked"] .el[data-status="blocked"],
body[data-filter="legacy"] .el[data-status="legacy"]{opacity:1}
body[data-filter] svg.lines{opacity:.18}
body[data-filter] .page-frame{opacity:.55}

/* Fenêtres. */
.modal{position:fixed;inset:0;z-index:50;display:none;align-items:flex-start;justify-content:center;
  padding:8vh 16px 16px;background:rgba(42,31,26,.34);backdrop-filter:blur(6px)}
.modal.open{display:flex}
.modal-card{width:min(720px,100%);max-height:80vh;overflow:auto;background:var(--paper);
  border:1px solid var(--line);border-radius:20px;box-shadow:0 30px 80px rgba(42,31,26,.3);padding:18px}
.modal-head{display:flex;gap:10px;align-items:center;justify-content:space-between;margin-bottom:12px}
.modal-head h2{font-size:18px;margin:0}
.modal-close{border:1px solid var(--line);background:#fff;border-radius:9px;padding:5px 10px;font-size:12px}
.search-row{display:flex;gap:8px}
#searchInput{flex:1;min-width:0;border:1px solid var(--line);background:#fff;border-radius:12px;
  padding:11px 13px;font-size:15px;outline:none}
#searchInput:focus{border-color:var(--accent);box-shadow:0 0 0 3px rgba(200,56,26,.12)}
#searchResults{display:grid;gap:6px;margin-top:12px}
.hit{text-align:left;border:1px solid transparent;background:#fff;border-radius:12px;padding:10px 12px}
.hit:hover{background:#fff7f1;border-color:#e9b3a6}
.hit-top{display:flex;gap:8px;align-items:center;margin-bottom:4px}
.hit-page{color:#fff;font-size:10px;font-weight:800;padding:2px 7px;border-radius:999px}
.hit-type{font-size:10px;color:var(--soft);text-transform:uppercase;letter-spacing:.08em}
.hit-text{font-size:13px;line-height:1.35;color:var(--ink)}
.muted{color:var(--mid);font-size:13px}
.journal-row{display:grid;grid-template-columns:90px 1fr;gap:10px;padding:9px 0;border-top:1px solid var(--line)}
.journal-row:first-child{border-top:0}
.journal-row time{font-size:11px;color:var(--mid);font-weight:700}
.journal-row p{margin:0;font-size:13px}
.help-grid{display:grid;grid-template-columns:auto 1fr;gap:8px 14px;font-size:13px}
.help-grid kbd{background:#f2ece1;border:1px solid var(--line);border-bottom-width:2px;border-radius:6px;
  padding:1px 6px;font-size:11px;font-family:ui-monospace,monospace;white-space:nowrap}
.help-grid span{color:var(--mid)}

/* Mode liste (mobile). */
#feed{position:fixed;inset:0;z-index:45;display:none;flex-direction:column;background:var(--bg);
  padding:16px;overflow:auto}
#feed.open{display:flex}
.feed-head{display:flex;align-items:center;justify-content:space-between;gap:12px;
  max-width:720px;width:100%;margin:0 auto 14px}
.feed-head h2{font-size:18px;margin:0}
.feed-head p{margin:3px 0 0;color:var(--mid);font-size:12px}
#feedList{display:grid;gap:10px;max-width:720px;width:100%;margin:0 auto}
.feed-card{--pc:#C8381A;text-align:left;background:var(--paper);border:1px solid var(--line);
  border-left:6px solid var(--pc);border-radius:16px;padding:14px;display:grid;gap:8px;
  box-shadow:0 4px 18px rgba(42,31,26,.07)}
.feed-card:hover{transform:translateY(-1px);box-shadow:0 8px 24px rgba(42,31,26,.12)}
.feed-top{display:flex;align-items:center;gap:8px}
.feed-dot{width:9px;height:9px;border-radius:50%;flex:none}
.feed-count{margin-left:auto;font-size:11px;color:var(--mid)}
.feed-stats{display:flex;gap:6px;flex-wrap:wrap}
.feed-stat{display:flex;align-items:center;gap:4px;font-size:10px;color:var(--mid);
  background:#f6f0e6;border-radius:999px;padding:3px 7px}
.feed-stat .dot{width:6px;height:6px;border-radius:50%}
.feed-open{color:var(--pc);font-weight:800;font-size:12px}

/* Mode édition. */
#editBtn[aria-pressed=true]{background:var(--accent);color:#fff;border-color:var(--accent)}
body[data-edit] .el{cursor:move}
body[data-edit] .el a,body[data-edit] .el iframe{pointer-events:none}
#editLayer{position:absolute;inset:0;z-index:22;pointer-events:none}
#selBox{position:absolute;display:none;border:2px solid var(--accent);border-radius:5px;pointer-events:none;
  box-shadow:0 0 0 1px rgba(255,255,255,.75) inset}
#selBox.on{display:block}
#selBox .sel-tag{position:absolute;left:0;bottom:calc(100% + 4px);background:var(--accent);color:#fff;
  font:800 10px/1 system-ui;padding:3px 6px;border-radius:5px;white-space:nowrap}
.sel-handle{position:absolute;width:10px;height:10px;margin:-6px 0 0 -6px;background:#fff;
  border:2px solid var(--accent);border-radius:3px;pointer-events:auto}
.sel-handle[data-dir=n]{left:50%;top:0;cursor:ns-resize}
.sel-handle[data-dir=s]{left:50%;top:100%;cursor:ns-resize}
.sel-handle[data-dir=e]{left:100%;top:50%;cursor:ew-resize}
.sel-handle[data-dir=w]{left:0;top:50%;cursor:ew-resize}
.sel-handle[data-dir=ne]{left:100%;top:0;cursor:nesw-resize}
.sel-handle[data-dir=nw]{left:0;top:0;cursor:nwse-resize}
.sel-handle[data-dir=se]{left:100%;top:100%;cursor:nwse-resize}
.sel-handle[data-dir=sw]{left:0;top:100%;cursor:nesw-resize}
.note-pin{position:absolute;transform:translate(-50%,-50%);width:26px;height:26px;padding:0;
  border-radius:50%;border:2px solid #fff;background:#F6B93B;color:#2a1f1a;font:800 12px/22px system-ui;
  text-align:center;pointer-events:auto;cursor:pointer;box-shadow:0 2px 8px rgba(0,0,0,.28);z-index:1}
.note-pin:hover{filter:brightness(1.06);transform:translate(-50%,-50%) scale(1.12)}
.note-pop{position:absolute;z-index:32;width:270px;background:#fff;border:1px solid var(--line);
  border-radius:14px;box-shadow:var(--shadow);padding:10px;pointer-events:auto}
.note-pop .note-head{display:flex;justify-content:space-between;align-items:center;gap:8px;margin-bottom:6px}
.note-pop textarea{width:100%;border:1px solid var(--line);border-radius:8px;padding:6px 8px;
  font-size:12px;resize:vertical;min-height:64px;background:#fffdf8}
.note-pop .muted{margin:6px 0 0;font-size:11px}
#inspector{position:absolute;z-index:26;top:16px;right:16px;bottom:16px;width:320px;display:none;
  flex-direction:column;background:rgba(255,253,248,.97);border:1px solid var(--line);border-radius:18px;
  box-shadow:var(--shadow);padding:12px;overflow:hidden;backdrop-filter:blur(18px)}
body[data-edit] #inspector{display:flex}
#inspBody{flex:1 1 auto;min-height:0;overflow:auto;padding-right:2px}
.insp-head,.insp-tools,.insp-hint,.insp-foot{flex:none}
.insp-head{display:flex;align-items:center;gap:8px;margin-bottom:10px}
.insp-head strong{font-size:14px;flex:none}
#editState{font-size:11px;color:var(--mid);overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.insp-head .mini{margin-left:auto;flex:none}
.insp-tools{display:grid;grid-template-columns:repeat(3,1fr);gap:6px;margin-bottom:10px}
.insp-tools button{border:1px solid var(--line);background:#fff;border-radius:9px;padding:7px 4px;
  font-size:11px;font-weight:800;color:var(--ink)}
.insp-tools button:hover{background:#fff4ee;border-color:#e9b3a6}
.insp-title{display:flex;gap:6px;align-items:center;flex-wrap:wrap;font-size:12px;margin:4px 0 8px}
.insp-title .pill{background:#f2ece1;border:1px solid var(--line);border-radius:999px;padding:2px 7px;
  font-size:10px;color:var(--mid)}
.fld{display:grid;grid-template-columns:72px 1fr;gap:6px;align-items:center;margin:5px 0}
.fld label{font-size:11px;color:var(--mid)}
.fld input,.fld select,.fld textarea{border:1px solid var(--line);background:#fff;border-radius:8px;
  padding:5px 7px;font-size:12px;width:100%;min-width:0;color:var(--ink)}
.fld textarea{min-height:56px;resize:vertical}
.fld input[type=color]{padding:2px;height:28px}
.insp-group{border-top:1px solid var(--line);margin-top:10px;padding-top:8px}
.insp-group h3{font-size:10px;letter-spacing:.08em;text-transform:uppercase;color:var(--mid);margin:0 0 6px}
.insp-actions{display:flex;flex-wrap:wrap;gap:5px;margin-top:8px}
.insp-actions button{border:1px solid var(--line);background:#fff;border-radius:8px;padding:5px 8px;
  font-size:11px;font-weight:700}
.insp-actions button:hover{background:#fff4ee;border-color:#e9b3a6}
.insp-actions button.danger{color:#C81E5A;border-color:#e9b3c4}
.insp-foot{display:flex;flex-wrap:wrap;gap:5px;border-top:1px solid var(--line);margin-top:auto;padding-top:10px}
.insp-foot button{border:1px solid var(--line);background:#fff;border-radius:8px;padding:5px 7px;
  font-size:11px;font-weight:700}
.insp-foot button:hover{background:#fff4ee}
.insp-foot button:disabled{opacity:.4;cursor:default}
.insp-foot #exportBtn{background:var(--accent);border-color:var(--accent);color:#fff}
.insp-hint{font-size:10px;color:var(--soft);margin:6px 0 0;line-height:1.35}
.mini{border:1px solid var(--line);background:#fff;border-radius:8px;padding:2px 7px;font-size:12px}

@media (max-width:900px){
  #hud{width:calc(100% - 24px);left:12px;right:12px;bottom:12px;top:auto;max-height:46vh}
  #hud.closed{width:calc(100% - 24px)}
  #minimap{display:none}
  #inspector{left:12px;right:12px;top:auto;bottom:12px;width:auto;max-height:54vh}
  #editState{display:none}
  .bar{padding:8px 10px;gap:6px}
  .brand h1{font-size:14px}
  #fresh{display:none}
  .icon{width:31px;height:31px}
  #hint{display:none}
  #printBtn{display:none}
}
@media (max-width:620px){
  .brand h1{max-width:128px}
  .zoom #fitPage{display:none}
  #tabs{padding:0 10px 8px}
}
@media (prefers-reduced-motion:reduce){
  *{transition:none!important}
}
@media print{
  @page{size:A4 landscape;margin:8mm}
  html,body{height:auto;overflow:visible;background:#fff}
  header,#hud,#minimap,#hint,.modal,#feed,.icon,.zoom,#editBtn,#inspector,#editLayer,#notePop{display:none!important}
  body{display:block}
  #vp{position:absolute;inset:0;height:100vh;background:#fff;background-image:none}
  body[data-zoom] .el .tx,
  body[data-zoom] .el.text,
  body[data-zoom] .el.link,
  body[data-zoom] .el .ttl{opacity:1!important}
  .el[data-status]::after{display:none}
}
</style>
</head>
<body>
<header>
  <div class="bar">
    <div class="brand"><span class="brand-dot"></span><h1>Ziko · canvas du projet</h1></div>
    <span id="fresh"></span>
    <span class="spacer"></span>
    <button id="searchBtn" class="icon" title="Rechercher (Ctrl+K)">⌕</button>
    <button id="journalBtn" class="icon" title="Journal des décisions">◷</button>
    <button id="feedBtn" class="icon" title="Liste des pages">☰</button>
    <button id="helpBtn" class="icon" title="Aide et raccourcis">?</button>
    <button id="printBtn" class="icon" title="Imprimer / exporter en PDF">⎙</button>
    <button id="editBtn" class="icon" title="Mode édition (E)" aria-pressed="false">✎</button>
    <div class="zoom">
      <button id="zoomOut" title="Zoom arrière (−)">−</button>
      <button id="zoomIn" title="Zoom avant (+)">+</button>
      <button id="fitAll" title="Tout voir (0)">⤢</button>
      <button id="fitPage" title="Cadrer la page active">□</button>
    </div>
  </div>
  <nav id="tabs"></nav>
</header>

<div id="vp">
  <div id="world"></div>
  <div id="editLayer">
    <div id="selBox" aria-hidden="true"></div>
    <div id="pins"></div>
  </div>

  <aside id="hud">
    <div class="hud-head">
      <div><small>Où on en est</small><h2 id="hudMilestone">Prochain jalon</h2></div>
      <button id="hudToggle" title="Replier le panneau">–</button>
    </div>
    <div class="hud-body">
      <p id="hudDetail"></p>
      <div class="progress"><span id="hudBar"></span></div>
      <div class="row"><span id="hudPct"></span><span id="hudDue"></span></div>
      <section><h3>Prochaines actions</h3><ul id="hudNext" class="hud-list"></ul></section>
      <section><h3>Ce qui bloque</h3><ul id="hudBlockers" class="hud-list"></ul></section>
      <section><h3>Avancement</h3><div id="hudAreas"></div></section>
      <section><h3>Statut <span id="filterState"></span></h3><div id="legend"></div></section>
      <section><h3>Ressources</h3><div id="resources"></div></section>
    </div>
  </aside>

  <div id="minimap" title="Cliquer pour se déplacer"></div>
  <div id="hint">Glisser · molette ou pincement · 0 pour tout voir · Ctrl+K pour chercher · E pour éditer</div>

  <aside id="inspector" aria-hidden="true" aria-label="Édition du canvas">
    <div class="insp-head">
      <strong>Édition</strong>
      <span id="editState">—</span>
      <button id="inspClose" class="mini" title="Quitter le mode édition">×</button>
    </div>
    <div class="insp-tools">
      <button data-add="text">+ Texte</button>
      <button data-add="shape">+ Forme</button>
      <button data-add="image">+ Image</button>
      <button data-add="link">+ Lien</button>
      <button data-add="note">+ Note</button>
      <button data-add="dup">Dupliquer</button>
    </div>
    <div id="inspBody"></div>
    <p class="insp-hint">Glisse pour déplacer, les poignées pour redimensionner. <kbd>Suppr</kbd> efface, <kbd>Ctrl/⌘+D</kbd> duplique, <kbd>Ctrl/⌘+Z</kbd> annule.</p>
    <div class="insp-foot">
      <button id="undoBtn" title="Annuler (Ctrl/⌘+Z)">↶ Annuler</button>
      <button id="redoBtn" title="Rétablir (Ctrl/⌘+Maj+Z)">↷ Rétablir</button>
      <button id="exportBtn" title="Télécharger edits.json">Exporter</button>
      <button id="importBtn" title="Charger un edits.json">Importer</button>
      <button id="resetBtn" title="Effacer le brouillon local">Réinitialiser</button>
    </div>
    <input id="imgInput" type="file" accept="image/*" hidden>
    <input id="jsonInput" type="file" accept="application/json,.json" hidden>
  </aside>
</div>

<div id="search" class="modal" aria-hidden="true">
  <div class="modal-card">
    <div class="modal-head"><h2>Chercher dans le canvas</h2><button class="modal-close" data-close="search">Esc</button></div>
    <div class="search-row"><input id="searchInput" placeholder="Un écran, une page, un mot-clé…" autocomplete="off"></div>
    <div id="searchResults"></div>
  </div>
</div>

<div id="journal" class="modal" aria-hidden="true">
  <div class="modal-card">
    <div class="modal-head"><h2>Journal des décisions</h2><button class="modal-close" data-close="journal">Fermer</button></div>
    <div id="journalList"></div>
  </div>
</div>

<div id="help" class="modal" aria-hidden="true">
  <div class="modal-card">
    <div class="modal-head"><h2>Aide et raccourcis</h2><button class="modal-close" data-close="help">Fermer</button></div>
    <div class="help-grid">
      <kbd>Glisser</kbd><span>Se déplacer dans le canvas</span>
      <kbd>Molette / pincement</kbd><span>Zoomer autour du curseur</span>
      <kbd>0</kbd><span>Tout voir (vue d'ensemble)</span>
      <kbd>1 – 8</kbd><span>Cadrer une page</span>
      <kbd>+ / −</kbd><span>Zoom avant / arrière</span>
      <kbd>Ctrl / ⌘ + K</kbd><span>Chercher un écran ou un mot</span>
      <kbd>/</kbd><span>Chercher</span>
      <kbd>Échap</kbd><span>Fermer une fenêtre, effacer le filtre</span>
      <kbd>?</kbd><span>Cette aide</span>
      <kbd>E</kbd><span>Entrer ou sortir du mode édition</span>
      <kbd>Suppr</kbd><span>Supprimer l'élément sélectionné</span>
      <kbd>Ctrl / ⌘ + D</kbd><span>Dupliquer la sélection</span>
      <kbd>Ctrl / ⌘ + Z</kbd><span>Annuler · + Maj pour rétablir</span>
      <kbd>Flèches</kbd><span>Déplacer de 8 px · + Maj de 1 px</span>
    </div>
    <p class="muted" style="margin:16px 0 0">Le panneau de gauche se replie. Les pastilles de statut sont cliquables : elles filtrent le canvas. La mini-carte en bas à droite permet de sauter ailleurs. En mode édition, « Exporter » télécharge un <code>edits.json</code> à déposer dans <code>canvas/</code> ; <code>build.py</code> le fusionne et extrait les images.</p>
  </div>
</div>

<div id="feed">
  <div class="feed-head">
    <div><h2>Les pages du canvas</h2><p>Une vue par zone, avec son état. Toucher une carte pour cadrer la page.</p></div>
    <button id="feedClose" class="modal-close">Fermer</button>
  </div>
  <div id="feedList"></div>
</div>

<script id="data" type="application/json">__DATA__</script>
<script>
const DATA = JSON.parse(document.getElementById('data').textContent);
const D = DATA.canvas || {pages:[], order:[], elements:{}};
const LAYOUT = DATA.layout || {};
const STATUS = DATA.status || {};
const ANNOT = DATA.annotations || {};
const LEGEND = ANNOT.legend || {
  done:{label:'Fait',color:'#0E9594'},
  current:{label:'En cours',color:'#D99A2B'},
  review:{label:'À valider',color:'#7B5EA7'},
  later:{label:'Plus tard',color:'#9A9188'},
  blocked:{label:'Bloqué',color:'#C81E5A'},
  legacy:{label:'Ancien',color:'#A8A096'}
};
let STATUS_BY_EL = {};
for (const [st, ids] of Object.entries(ANNOT.status || {})) {
  for (const id of (ids || [])) STATUS_BY_EL[id] = st;
}
const DEFAULT_COLORS = ['#C8381A','#7B5EA7','#2F6F8F','#0E9594','#B9822A','#7D7166'];
const PAGE_META = {};
(D.pages || []).forEach((p, i) => {
  const l = (LAYOUT.pages || {})[p.id] || {};
  PAGE_META[p.id] = {
    id: p.id, name: p.name, index: i,
    origin: Array.isArray(l.origin) ? l.origin : [0, 0],
    color: l.color || DEFAULT_COLORS[i % DEFAULT_COLORS.length]
  };
});
const NAMED = {white:'#ffffff',peach:'#ffe4d6',green:'#dcefe3',yellow:'#fff1c2',blue:'#e3ecf8',
  purple:'#ece3f5',red:'#fbe1ea',gray:'#efece6',grey:'#efece6'};
const col = c => c == null ? null : (NAMED[c] || c);

const $ = s => document.querySelector(s);
const el = (tag, cls, text) => {
  const n = document.createElement(tag);
  if (cls) n.className = cls;
  if (text != null) n.textContent = text;
  return n;
};
const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
const plain = s => String(s || '').replace(/\*\*/g, '').replace(/`/g, '').replace(/\s+/g, ' ').trim();

function dark(hex) {
  if (!hex || hex[0] !== '#' || hex.length < 7) return false;
  const [r,g,b] = [1,3,5].map(i => parseInt(hex.substr(i,2),16)/255)
    .map(v => v <= .03928 ? v/12.92 : ((v+.055)/1.055)**2.4);
  return .2126*r + .7152*g + .0722*b < .25;
}
function hexToRgba(hex, a) {
  if (!hex || hex[0] !== '#' || hex.length < 7) return `rgba(42,31,26,${a})`;
  const [r,g,b] = [1,3,5].map(i => parseInt(hex.substr(i,2),16));
  return `rgba(${r},${g},${b},${a})`;
}
function frDate(value) {
  if (!value) return '';
  const d = new Date(String(value) + 'T12:00:00');
  if (isNaN(d)) return String(value);
  return d.toLocaleDateString('fr-FR', {day:'numeric', month:'short', year:'numeric'});
}
function ageDays(value) {
  if (!value) return null;
  const d = new Date(String(value) + 'T12:00:00');
  if (isNaN(d)) return null;
  const now = new Date();
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate(), 12);
  return Math.round((today - d) / 86400000);
}

// Le texte du canvas est rendu en nœuds DOM (jamais via innerHTML) :
// **gras**, `code`, listes « - » et retours à la ligne.
function inline(parent, s) {
  const re = /\*\*(.+?)\*\*|`(.+?)`/g; let last = 0, m;
  while ((m = re.exec(s))) {
    if (m.index > last) parent.append(s.slice(last, m.index));
    const n = document.createElement(m[1] != null ? 'b' : 'code');
    n.textContent = m[1] != null ? m[1] : m[2];
    parent.append(n);
    last = re.lastIndex;
  }
  if (last < s.length) parent.append(s.slice(last));
}
function md(s) {
  const frag = document.createDocumentFragment(); let ul = null, first = true;
  for (const l of String(s || '').split('\n')) {
    const m = l.match(/^\s*[-•] (.*)/);
    if (m) {
      if (!ul) { ul = document.createElement('ul'); frag.append(ul); }
      const li = document.createElement('li'); inline(li, m[1]); ul.append(li); continue;
    }
    if (ul) { ul = null; } else if (!first) frag.append(document.createElement('br'));
    inline(frag, l); first = false;
  }
  return frag;
}

// Les adresses viennent du JSON : images locales, assets du projet, ou data:image.
const LOCAL_ASSET_DIRS = 'design-system|logo|play-store|maquettes';
// Les images data: sont rendues via des URL blob : on les libère à chaque rendu.
const BLOB_URLS = [];
function safeSrc(u) {
  u = String(u || '');
  const m = u.match(/^images\/((?:[\w.-]+\/)*[\w.-]+)$/);
  if (m) return 'images/' + m[1].split('/').map(encodeURIComponent).join('/');
  const local = u.match(new RegExp(`^\\.\\.\\/(${LOCAL_ASSET_DIRS})\\/((?:[\\w.-]+\\/)*[\\w.-]+)$`));
  if (local) return '../' + local[1] + '/' + local[2].split('/').map(encodeURIComponent).join('/');
  const d = u.match(/^data:(image\/[\w.+-]+)(;base64)?,(.*)$/s);
  if (!d) return '';
  const body = d[2] ? Uint8Array.from(atob(d[3]), c => c.charCodeAt(0)) : decodeURIComponent(d[3]);
  const url = URL.createObjectURL(new Blob([body], {type: d[1]}));
  BLOB_URLS.push(url);
  return url;
}
function safeHref(u) {
  u = String(u || '');
  if (/^(\.\.?\/|[\w.-]+\/)/.test(u) && !u.includes(':')) return u;
  try { const x = new URL(u); return x.protocol === 'https:' ? x.href : '#'; }
  catch { return '#'; }
}

const world = document.getElementById('world');
const vp = document.getElementById('vp');
const tabs = document.getElementById('tabs');
const hud = document.getElementById('hud');
let boxes = {}, pageBounds = {}, worldBounds = null, searchIndex = [];
let pageFrameEls = [], pageLabelEls = [];
let view = {x:0, y:0, k:.2}, activePage = null, activeFilter = null;
let anim = null, animating = false, isFitAll = true;
let hudOpen = window.innerWidth > 900;

function pageOrigin(pageId) {
  return (PAGE_META[pageId] && PAGE_META[pageId].origin) || [0, 0];
}

function anchor(b, side) {
  if (!b) return [0, 0];
  const m = {
    left:  [b.x, b.y + b.h/2],
    right: [b.x + b.w, b.y + b.h/2],
    top:   [b.x + b.w/2, b.y],
    bottom:[b.x + b.w/2, b.y + b.h]
  };
  return m[side] || [b.x + b.w/2, b.y + b.h/2];
}
function isKey(e) {
  if (e.type === 'container') return true;
  const t = String(e.text || '');
  if (e.type === 'text') return e.size === 'large' || e.size === 'title' || (t.length < 70 && /^\*\*/.test(t));
  if (e.type === 'shape') return e.size === 'large' || e.size === 'title' || t.length < 60;
  return false;
}

function render() {
  if (anim) { cancelAnimationFrame(anim); anim = null; animating = false; }
  for (const u of BLOB_URLS) URL.revokeObjectURL(u);
  BLOB_URLS.length = 0;
  world.innerHTML = '';
  boxes = {}; pageBounds = {}; worldBounds = null;
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  svg.classList.add('lines');
  svg.innerHTML = '<defs><marker id="ah" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M0 0L10 5L0 10z" fill="#6e6259"/></marker></defs>';

  const all = D.order.map(id => [id, D.elements[id]]).filter(([, e]) => e);
  const sorted = all.slice().sort((a, b) =>
    (a[1].type === 'container' ? 0 : 1) - (b[1].type === 'container' ? 0 : 1));

  for (const [id, e] of sorted) {
    if (e.type === 'arrow' || e.type === 'stroke') continue;
    const meta = PAGE_META[e.page];
    if (!meta) continue;
    const [ox, oy] = meta.origin;
    const x = (e.x || 0) + ox, y = (e.y || 0) + oy;
    let n = null;

    if (e.type === 'container') {
      n = el('div', 'el container');
      const t = el('div', 'ttl', e.text || ''); n.append(t);
      if (e.color && e.color !== 'white') n.style.background = col(e.color);
    } else if (e.type === 'shape') {
      n = el('div', 'el shape k-' + (e.kind || 'rect') + ' s-' + (e.size || 'body'));
      const bg = col(e.color) || '#fff';
      n.style.background = bg;
      if (dark(bg)) n.style.color = '#fff';
      if (e.stroke) n.style.borderColor = e.stroke;
      const tx = el('div', 'tx'); tx.style.textAlign = e.textAlign || 'center'; tx.append(md(e.text)); n.append(tx);
    } else if (e.type === 'text') {
      n = el('div', 'el text s-' + (e.size || 'body'));
      if (e.color) n.style.color = col(e.color);
      if (e.wrap) n.style.width = e.wrap + 'px'; else n.style.whiteSpace = 'nowrap';
      n.append(md(e.text));
    } else if (e.type === 'image') {
      n = el('div', 'el imgwrap');
      const img = el('img');
      img.src = safeSrc(e.src); img.loading = 'lazy'; img.alt = e.alt || plain(e.text) || '';
      img.title = img.alt;
      n.append(img);
    } else if (e.type === 'link') {
      n = el('a', 'el link');
      n.href = safeHref(e.href); n.target = '_blank'; n.rel = 'noopener';
      n.textContent = '↗ ' + (e.title || e.href || 'lien');
      n.title = e.title || e.href || '';
    } else if (e.type === 'html') {
      n = el('div', 'el htmlwrap');
      const fr = el('iframe'); fr.setAttribute('sandbox', 'allow-scripts'); fr.srcdoc = e.html || '';
      n.append(fr);
    } else {
      continue;
    }

    n.dataset.id = id; n.dataset.page = e.page;
    if (isKey(e)) n.classList.add('key');
    const st = STATUS_BY_EL[id];
    if (st) {
      const info = LEGEND[st] || {label: st, color: '#999'};
      n.dataset.status = st;
      n.dataset.statusLabel = info.label;
      n.style.setProperty('--sc', info.color);
    }
    n.style.left = x + 'px'; n.style.top = y + 'px';
    if (e.w) n.style.width = e.w + 'px';
    if (e.h) n.style.height = e.h + 'px';
    world.appendChild(n);

    const w = e.w || n.offsetWidth || 200;
    const h = e.h || n.offsetHeight || 40;
    boxes[id] = {x, y, w, h, page: e.page, el: n};
  }

  // Tracés libres.
  for (const [id, e] of all) {
    if (e.type !== 'stroke') continue;
    const [ox, oy] = pageOrigin(e.page);
    const p = e.points || []; const pts = [];
    for (let i = 0; i < p.length; i += 2) pts.push(((e.x || 0) + ox + p[i]) + ',' + ((e.y || 0) + oy + p[i+1]));
    const pl = document.createElementNS('http://www.w3.org/2000/svg', 'polyline');
    pl.setAttribute('points', pts.join(' '));
    pl.setAttribute('fill', 'none');
    pl.setAttribute('stroke', col(e.color) || '#2a1f1a');
    pl.setAttribute('stroke-width', e.width || 2);
    pl.setAttribute('stroke-linecap', 'round');
    svg.appendChild(pl);
  }

  // Flèches : soit deux identifiants, soit deux points fixes.
  for (const [id, e] of all) {
    if (e.type !== 'arrow') continue;
    const [ox, oy] = pageOrigin(e.page);
    let x1, y1, x2, y2;
    if (Array.isArray(e.from)) { x1 = e.from[0] + ox; y1 = e.from[1] + oy; }
    else if (boxes[e.from]) { [x1, y1] = anchor(boxes[e.from], e.fromSide); }
    else continue;
    if (Array.isArray(e.to)) { x2 = e.to[0] + ox; y2 = e.to[1] + oy; }
    else if (boxes[e.to]) { [x2, y2] = anchor(boxes[e.to], e.toSide); }
    else continue;
    const ln = document.createElementNS('http://www.w3.org/2000/svg', 'line');
    Object.entries({x1, y1, x2, y2, stroke: col(e.color) || '#6e6259', 'stroke-width': 2})
      .forEach(([k, v]) => ln.setAttribute(k, v));
    if (e.dash) ln.setAttribute('stroke-dasharray', '8 6');
    if (e.head !== 'none') ln.setAttribute('marker-end', 'url(#ah)');
    svg.appendChild(ln);
    if (e.label) {
      const t = document.createElementNS('http://www.w3.org/2000/svg', 'text');
      t.setAttribute('x', (x1 + x2) / 2); t.setAttribute('y', (y1 + y2) / 2 - 6);
      t.setAttribute('text-anchor', 'middle'); t.setAttribute('font-size', '13');
      t.setAttribute('fill', '#6e6259'); t.textContent = e.label;
      svg.appendChild(t);
    }
  }

  world.appendChild(svg);
  renderFrames();
  buildMinimap();
  buildSearchIndex();
  apply();
}

function renderFrames() {
  const bb = {};
  for (const b of Object.values(boxes)) {
    const o = bb[b.page] || (bb[b.page] = {minX: Infinity, minY: Infinity, maxX: -Infinity, maxY: -Infinity});
    o.minX = Math.min(o.minX, b.x); o.minY = Math.min(o.minY, b.y);
    o.maxX = Math.max(o.maxX, b.x + b.w); o.maxY = Math.max(o.maxY, b.y + b.h);
  }
  pageBounds = {};
  pageFrameEls = []; pageLabelEls = [];
  const pad = Number(LAYOUT.padding || 60);
  const frames = [];
  for (const p of D.pages) {
    const o = bb[p.id];
    if (!o) continue;
    const x = o.minX - pad, y = o.minY - pad;
    const w = o.maxX - o.minX + pad * 2, h = o.maxY - o.minY + pad * 2;
    pageBounds[p.id] = {x, y, w, h, minX: x, minY: y, maxX: x + w, maxY: y + h};
    const meta = PAGE_META[p.id];
    const f = el('div', 'page-frame'); f.dataset.page = p.id;
    f.style.left = x + 'px'; f.style.top = y + 'px';
    f.style.width = w + 'px'; f.style.height = h + 'px';
    f.style.borderColor = hexToRgba(meta.color, .42);
    f.style.background = hexToRgba(meta.color, .035);
    const count = Object.values(D.elements).filter(e => e.page === p.id).length;
    const lab = el('button', 'pf-label', meta.name + ' · ' + count);
    lab.style.background = meta.color;
    lab.title = 'Cadrer ' + meta.name;
    lab.onclick = ev => { ev.stopPropagation(); flyToPage(p.id); };
    f.appendChild(lab);
    frames.push(f);
    pageFrameEls.push(f);
    pageLabelEls.push(lab);
  }
  for (let i = frames.length - 1; i >= 0; i--) world.prepend(frames[i]);

  let minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity;
  for (const b of Object.values(pageBounds)) {
    minX = Math.min(minX, b.x); minY = Math.min(minY, b.y);
    maxX = Math.max(maxX, b.x + b.w); maxY = Math.max(maxY, b.y + b.h);
  }
  if (minX < Infinity) {
    worldBounds = {minX: minX - 40, minY: minY - 40, maxX: maxX + 40, maxY: maxY + 40};
    worldBounds.w = worldBounds.maxX - worldBounds.minX;
    worldBounds.h = worldBounds.maxY - worldBounds.minY;
  }
}

function buildMinimap() {
  const mm = document.getElementById('minimap');
  mm.innerHTML = '';
  if (!worldBounds) return;
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  svg.setAttribute('viewBox', `${worldBounds.minX} ${worldBounds.minY} ${worldBounds.w} ${worldBounds.h}`);
  svg.setAttribute('preserveAspectRatio', 'xMidYMid meet');
  for (const p of D.pages) {
    const b = pageBounds[p.id];
    if (!b) continue;
    const r = document.createElementNS('http://www.w3.org/2000/svg', 'rect');
    r.setAttribute('x', b.x); r.setAttribute('y', b.y);
    r.setAttribute('width', b.w); r.setAttribute('height', b.h);
    r.setAttribute('rx', '24');
    r.setAttribute('fill', PAGE_META[p.id].color);
    r.setAttribute('opacity', '.22');
    svg.appendChild(r);
  }
  const v = document.createElementNS('http://www.w3.org/2000/svg', 'rect');
  v.id = 'mm-view';
  v.setAttribute('fill', 'rgba(200,56,26,.12)');
  v.setAttribute('stroke', '#C8381A');
  v.setAttribute('stroke-width', '6');
  v.setAttribute('vector-effect', 'non-scaling-stroke');
  v.setAttribute('rx', '8');
  svg.appendChild(v);
  mm.appendChild(svg);
  mm.appendChild(el('div', 'mm-label', 'Plan'));
  updateMinimap();
}

function updateMinimap() {
  const v = document.getElementById('mm-view');
  if (!v) return;
  const wx = (-view.x) / view.k, wy = (-view.y) / view.k;
  const ww = vp.clientWidth / view.k, wh = vp.clientHeight / view.k;
  v.setAttribute('x', wx); v.setAttribute('y', wy);
  v.setAttribute('width', ww); v.setAttribute('height', wh);
}

function apply() {
  world.style.transform = `translate(${view.x}px,${view.y}px) scale(${view.k})`;
  const g = Math.max(8, 40 * view.k);
  vp.style.backgroundSize = `${g}px ${g}px`;
  vp.style.backgroundPosition = `${view.x}px ${view.y}px`;
  document.body.dataset.zoom = view.k < .12 ? 'far' : view.k < .18 ? 'mid' : 'near';
  // Les cadres et libellés de page gardent une taille écran constante.
  const inv = 1 / Math.max(view.k, .02);
  for (const f of pageFrameEls) {
    f.style.borderWidth = Math.max(1, 2 * inv) + 'px';
    f.style.borderRadius = Math.max(10, 26 * inv) + 'px';
  }
  for (const l of pageLabelEls) l.style.transform = `scale(${inv})`;
  updateMinimap();
  if (editReady) updateEditUI();
  if (!animating) updateActiveTab();
  saveView();
}

function updateActiveTab() {
  let pid = null;
  if (view.k >= .16 && worldBounds) {
    const W = vp.clientWidth, H = vp.clientHeight;
    const wx = (W/2 - view.x) / view.k, wy = (H/2 - view.y) / view.k;
    for (const [id, b] of Object.entries(pageBounds)) {
      if (wx >= b.x && wx <= b.x + b.w && wy >= b.y && wy <= b.y + b.h) { pid = id; break; }
    }
  }
  setActivePage(pid);
}
function setActivePage(pid) {
  activePage = pid;
  for (const b of tabs.querySelectorAll('button')) {
    b.setAttribute('aria-pressed', String((pid == null && b.dataset.id === 'all') || b.dataset.id === pid));
  }
}

function setHash(id) {
  try { history.replaceState(null, '', id ? '#' + id : location.pathname + location.search); } catch {}
}

function animateTo(target, duration = 480) {
  if (anim) cancelAnimationFrame(anim);
  const from = {...view};
  const t0 = performance.now();
  animating = true;
  const ease = t => t < .5 ? 4*t*t*t : 1 - Math.pow(-2*t + 2, 3) / 2;
  const step = now => {
    const p = Math.min(1, (now - t0) / duration);
    const e = ease(p);
    view = {
      x: from.x + (target.x - from.x) * e,
      y: from.y + (target.y - from.y) * e,
      k: from.k + (target.k - from.k) * e
    };
    apply();
    if (p < 1) { anim = requestAnimationFrame(step); }
    else { anim = null; animating = false; apply(); }
  };
  anim = requestAnimationFrame(step);
}
function cancelAnim() {
  if (anim) { cancelAnimationFrame(anim); anim = null; animating = false; }
}

function fitAll(animate = true) {
  if (!worldBounds) { apply(); return; }
  const W = vp.clientWidth, H = vp.clientHeight;
  const left = (hudOpen && W > 900) ? 330 : 16;
  const right = (editMode && W > 1000) ? 344 : 0;
  const pad = 28;
  const k = Math.max(.02, Math.min((W - left - right - pad*2) / worldBounds.w, (H - pad*2) / worldBounds.h, 1));
  const target = {
    k,
    x: left + (W - left - right - worldBounds.w*k) / 2 - worldBounds.minX*k,
    y: (H - worldBounds.h*k) / 2 - worldBounds.minY*k
  };
  isFitAll = true;
  setActivePage(null);
  setHash('');
  if (animate) animateTo(target); else { view = target; apply(); }
}

function printFit() {
  if (!worldBounds) return;
  // A4 paysage, marges de 8 mm : 1062 × 733 px à 96 dpi.
  const W = 1062, H = 733;
  const k = Math.max(.02, Math.min(W / worldBounds.w, H / worldBounds.h, 1));
  const target = {
    k,
    x: (W - worldBounds.w*k) / 2 - worldBounds.minX*k,
    y: (H - worldBounds.h*k) / 2 - worldBounds.minY*k
  };
  view = target;
  setActivePage(null);
  apply();
}

function flyToPage(pid, animate = true) {
  const b = pageBounds[pid];
  if (!b) return;
  const W = vp.clientWidth, H = vp.clientHeight;
  const left = (hudOpen && W > 900) ? 330 : 16;
  const right = (editMode && W > 1000) ? 344 : 0;
  const pad = 56;
  const k = Math.max(.05, Math.min((W - left - right - pad*2) / b.w, (H - pad*2) / b.h, 1.15));
  const target = {
    k,
    x: left + (W - left - right - b.w*k) / 2 - b.x*k,
    y: (H - b.h*k) / 2 - b.y*k
  };
  isFitAll = false;
  setActivePage(pid);
  setHash(pid);
  if (animate) animateTo(target); else { view = target; apply(); }
}

function flyToElement(id, animate = true) {
  const b = boxes[id];
  if (!b) return;
  const e = D.elements[id] || {};
  const W = vp.clientWidth, H = vp.clientHeight;
  const left = (hudOpen && W > 900) ? 330 : 16;
  const right = (editMode && W > 1000) ? 344 : 0;
  const availW = Math.max(240, W - left - right - 80);
  const availH = Math.max(240, H - 100);
  const fit = Math.min(availW / Math.max(b.w, 1), availH / Math.max(b.h, 1));
  const cap = (e.type === 'link' || e.type === 'text') ? 1.0 : 1.35;
  const k = clamp(Math.min(cap, Math.max(.3, fit)), .2, 1.5);
  const target = {
    k,
    x: left + (W - left - right) / 2 - (b.x + b.w/2) * k,
    y: H/2 - (b.y + b.h/2) * k
  };
  isFitAll = false;
  setActivePage(b.page);
  setHash(id);
  if (animate) animateTo(target); else { view = target; apply(); }
  flash(b.el);
}
function flash(node) {
  if (!node) return;
  node.classList.add('flash');
  setTimeout(() => node.classList.remove('flash'), 1400);
}

function zoomAt(f, cx, cy) {
  cancelAnim();
  const k = clamp(view.k * f, .02, 3);
  if (k === view.k) return;
  const r = k / view.k;
  view.x = cx - (cx - view.x) * r;
  view.y = cy - (cy - view.y) * r;
  view.k = k;
  isFitAll = false;
  apply();
}
function centerZoom(f) {
  const W = vp.clientWidth, H = vp.clientHeight;
  const left = (hudOpen && W > 900) ? 330 : 16;
  zoomAt(f, left + (W - left) / 2, H / 2);
}

function renderTabs() {
  const all = el('button', 'tab', 'Ensemble');
  all.dataset.id = 'all';
  all.onclick = () => fitAll();
  tabs.append(all);
  for (const p of D.pages) {
    const b = el('button', 'tab');
    b.dataset.id = p.id;
    const d = el('span', 'dot'); d.style.background = PAGE_META[p.id].color;
    b.append(d, document.createTextNode(p.name));
    b.title = 'Cadrer ' + p.name;
    b.onclick = () => flyToPage(p.id);
    tabs.append(b);
  }
  setActivePage(null);
}

function fillList(id, items, kind) {
  const ul = document.getElementById(id);
  ul.innerHTML = '';
  for (const t of (items || [])) {
    const li = el('li');
    const dot = el('span', 'li-dot ' + kind);
    li.append(dot, document.createTextNode(t));
    ul.append(li);
  }
}

function renderHUD() {
  const m = STATUS.milestone || {};
  document.getElementById('hudMilestone').textContent = m.name || 'Prochain jalon';
  document.getElementById('hudDetail').textContent = m.detail || '';
  const pct = Math.round((m.progress || 0) * 100);
  const bar = document.getElementById('hudBar');
  bar.style.width = pct + '%';
  bar.style.background = m.color || 'var(--accent)';
  document.getElementById('hudPct').textContent = pct ? 'avancement estimé ' + pct + ' %' : '';
  document.getElementById('hudDue').textContent = m.due ? 'pour ' + frDate(m.due) : '';
  fillList('hudNext', STATUS.next, 'next');
  fillList('hudBlockers', STATUS.blockers, 'blocked');

  const areas = document.getElementById('hudAreas');
  areas.innerHTML = '';
  for (const a of (STATUS.areas || [])) {
    const wrap = el('div', 'area');
    const top = el('div', 'area-top');
    top.append(el('span', '', a.label), el('span', '', a.done + '/' + a.total));
    const b = el('div', 'area-bar');
    const f = el('span');
    f.style.width = Math.round(100 * a.done / Math.max(1, a.total)) + '%';
    f.style.background = a.color || 'var(--accent)';
    b.append(f);
    wrap.append(top, b);
    areas.append(wrap);
  }

  const leg = document.getElementById('legend');
  leg.innerHTML = '';
  const all = el('button', 'leg active', 'Tout');
  all.dataset.status = '';
  all.onclick = () => setFilter(null);
  leg.append(all);
  for (const [key, info] of Object.entries(LEGEND)) {
    const ids = (ANNOT.status || {})[key] || [];
    if (!ids.length) continue;
    const b = el('button', 'leg');
    b.dataset.status = key;
    const d = el('span', 'dot'); d.style.background = info.color;
    b.append(d, document.createTextNode(info.label + ' '), el('b', '', String(ids.length)));
    b.onclick = () => setFilter(key);
    leg.append(b);
  }

  const res = document.getElementById('resources');
  res.innerHTML = '';
  for (const r of (STATUS.resources || [])) {
    const a = el('a', '', r.label);
    a.href = r.href; a.target = '_blank'; a.rel = 'noopener';
    res.append(a);
  }
}

function setFilter(st) {
  activeFilter = (st && st === activeFilter) ? null : (st || null);
  if (activeFilter) document.body.dataset.filter = activeFilter;
  else delete document.body.dataset.filter;
  document.querySelectorAll('#legend .leg').forEach(b => {
    b.classList.toggle('active', activeFilter ? b.dataset.status === activeFilter : b.dataset.status === '');
  });
  document.getElementById('filterState').textContent = activeFilter ? '· ' + LEGEND[activeFilter].label : '';
}

function renderFresh() {
  const updated = STATUS.updated || D.exported || '';
  const snapshot = STATUS.snapshot || updated;
  const days = updated ? ageDays(updated) : null;
  const b = document.getElementById('fresh');
  let txt = 'Photo du ' + frDate(snapshot);
  if (days != null) {
    txt += ' · maj ' + (days <= 0 ? "aujourd'hui" : days === 1 ? 'hier' : 'il y a ' + days + ' j');
  }
  b.textContent = txt;
  b.classList.toggle('stale', days != null && days > 14);
  b.title = updated ? 'Dernière mise à jour : ' + updated : '';
}

function renderJournal() {
  const list = document.getElementById('journalList');
  list.innerHTML = '';
  const items = STATUS.journal || [];
  if (!items.length) { list.append(el('p', 'muted', 'Aucune entrée.')); return; }
  for (const it of items) {
    const row = el('div', 'journal-row');
    row.append(el('time', '', frDate(it.date)), el('p', '', it.text));
    list.append(row);
  }
}

function buildSearchIndex() {
  searchIndex = [];
  for (const id of D.order) {
    const e = D.elements[id], b = boxes[id];
    if (!e || !b) continue;
    const t = plain([e.title, e.text].filter(Boolean).join(' '));
    if (!t) continue;
    searchIndex.push({id, page: e.page, type: e.type, text: t, box: b});
  }
}

function renderSearch(q) {
  const out = document.getElementById('searchResults');
  out.innerHTML = '';
  const ql = q.trim().toLowerCase();
  if (!ql) {
    out.append(el('p', 'muted', 'Cherche un écran, une page, un mot-clé. Les résultats s’ouvrent directement sur la carte.'));
    return;
  }
  const hits = searchIndex.filter(x => x.text.toLowerCase().includes(ql)).slice(0, 60);
  if (!hits.length) { out.append(el('p', 'muted', 'Aucun résultat.')); return; }
  for (const h of hits) {
    const b = el('button', 'hit');
    const top = el('div', 'hit-top');
    const chip = el('span', 'hit-page', PAGE_META[h.page].name);
    chip.style.background = PAGE_META[h.page].color;
    top.append(chip, el('span', 'hit-type', h.type));
    const tx = el('div', 'hit-text', h.text.length > 180 ? h.text.slice(0, 180) + '…' : h.text);
    b.append(top, tx);
    b.onclick = () => {
      closeModal('search');
      if (editMode) selectElement(h.id);
      flyToElement(h.id);
    };
    out.append(b);
  }
}

function renderFeed() {
  const list = document.getElementById('feedList');
  list.innerHTML = '';

  const all = el('button', 'feed-card');
  all.style.setProperty('--pc', '#C8381A');
  const allTop = el('div', 'feed-top');
  const allDot = el('span', 'feed-dot'); allDot.style.background = '#C8381A';
  allTop.append(allDot, el('strong', '', 'Vue d’ensemble'), el('span', 'feed-count', D.pages.length + ' pages'));
  all.append(allTop, el('span', 'feed-open', 'Tout voir →'));
  all.onclick = () => { document.getElementById('feed').classList.remove('open'); fitAll(); };
  list.append(all);

  for (const p of D.pages) {
    const count = Object.values(D.elements).filter(e => e.page === p.id).length;
    const card = el('button', 'feed-card');
    card.style.setProperty('--pc', PAGE_META[p.id].color);
    const top = el('div', 'feed-top');
    const dot = el('span', 'feed-dot'); dot.style.background = PAGE_META[p.id].color;
    top.append(dot, el('strong', '', p.name), el('span', 'feed-count', count + ' éléments'));
    const stats = el('div', 'feed-stats');
    for (const [st, info] of Object.entries(LEGEND)) {
      const n = ((ANNOT.status || {})[st] || []).filter(id => D.elements[id] && D.elements[id].page === p.id).length;
      if (!n) continue;
      const c = el('span', 'feed-stat');
      const d = el('span', 'dot'); d.style.background = info.color;
      c.append(d, document.createTextNode(info.label + ' ' + n));
      stats.append(c);
    }
    card.append(top, stats, el('span', 'feed-open', 'Ouvrir →'));
    card.onclick = () => { document.getElementById('feed').classList.remove('open'); flyToPage(p.id); };
    list.append(card);
  }
}

function openModal(id) {
  const m = document.getElementById(id);
  if (!m) return;
  m.classList.add('open');
  m.setAttribute('aria-hidden', 'false');
}
function closeModal(id) {
  const m = document.getElementById(id);
  if (!m) return;
  m.classList.remove('open');
  m.setAttribute('aria-hidden', 'true');
}
function closeAll() {
  ['search', 'journal', 'help'].forEach(closeModal);
  document.getElementById('feed').classList.remove('open');
}
function openSearch() {
  openModal('search');
  const inp = document.getElementById('searchInput');
  inp.value = '';
  renderSearch('');
  setTimeout(() => inp.focus(), 50);
}

function goHash(hash, animate) {
  if (!hash) return false;
  const id = decodeURIComponent(String(hash).replace(/^#/, ''));
  if (PAGE_META[id]) { flyToPage(id, animate); return true; }
  if (boxes[id]) { flyToElement(id, animate); return true; }
  return false;
}

let saveTimer = null;
function saveView() {
  try {
    if (saveTimer) clearTimeout(saveTimer);
    saveTimer = setTimeout(() => {
      try { localStorage.setItem('ziko-canvas-view', JSON.stringify({view, page: activePage})); } catch {}
    }, 300);
  } catch {}
}
function restoreView() {
  try {
    const s = JSON.parse(localStorage.getItem('ziko-canvas-view') || 'null');
    if (s && s.view && isFinite(s.view.k) && s.view.k > 0) {
      view = s.view;
      if (s.page && PAGE_META[s.page]) setActivePage(s.page);
      return true;
    }
  } catch {}
  return false;
}

function initEvents() {
  document.getElementById('searchBtn').onclick = openSearch;
  document.getElementById('journalBtn').onclick = () => openModal('journal');
  document.getElementById('helpBtn').onclick = () => openModal('help');
  document.getElementById('feedBtn').onclick = () => { renderFeed(); document.getElementById('feed').classList.add('open'); };
  document.getElementById('feedClose').onclick = () => document.getElementById('feed').classList.remove('open');
  // Imprime la vue d'ensemble sur une page A4 paysage, puis restaure la caméra.
  document.getElementById('printBtn').onclick = () => window.print();
  document.getElementById('editBtn').onclick = () => setEditMode(!editMode);

  let printSaved = null;
  window.addEventListener('beforeprint', () => {
    if (printSaved) return;
    printSaved = {...view, page: activePage};
    printFit();
  });
  window.addEventListener('afterprint', () => {
    if (!printSaved) return;
    view = {x: printSaved.x, y: printSaved.y, k: printSaved.k};
    setActivePage(printSaved.page);
    isFitAll = false;
    apply();
    printSaved = null;
  });
  document.getElementById('zoomIn').onclick = () => centerZoom(1.25);
  document.getElementById('zoomOut').onclick = () => centerZoom(1/1.25);
  document.getElementById('fitAll').onclick = () => fitAll();
  document.getElementById('fitPage').onclick = () => activePage ? flyToPage(activePage) : fitAll();

  if (!hudOpen) hud.classList.add('closed');
  document.getElementById('hudToggle').textContent = hudOpen ? '–' : '+';
  document.getElementById('hudToggle').onclick = () => {
    hudOpen = !hudOpen;
    hud.classList.toggle('closed', !hudOpen);
    document.getElementById('hudToggle').textContent = hudOpen ? '–' : '+';
    if (isFitAll) fitAll(false); else apply();
  };

  document.querySelectorAll('[data-close]').forEach(b => {
    b.onclick = () => closeModal(b.dataset.close);
  });
  document.querySelectorAll('.modal').forEach(m => {
    m.addEventListener('pointerdown', e => { if (e.target === m) closeModal(m.id); });
  });
  document.getElementById('searchInput').addEventListener('input', e => renderSearch(e.target.value));

  let drag = null, dragTarget = null;
  const pts = new Map();
  vp.addEventListener('pointerdown', e => {
    if (e.target.closest('#hud,#minimap,#inspector,#editLayer,.pf-label,a,iframe,button,input')) return;
    cancelAnim();
    vp.setPointerCapture(e.pointerId);
    pts.set(e.pointerId, [e.clientX, e.clientY]);
    drag = {x: e.clientX, y: e.clientY};
    dragTarget = e.target;
    vp.classList.add('drag');
  });
  vp.addEventListener('pointermove', e => {
    if (!pts.has(e.pointerId)) return;
    const prev = pts.get(e.pointerId);
    pts.set(e.pointerId, [e.clientX, e.clientY]);
    if (pts.size === 2) {
      const [a, b] = [...pts.values()];
      const other = [...pts.entries()].find(([k]) => k !== e.pointerId)[1];
      const d0 = Math.hypot(prev[0] - other[0], prev[1] - other[1]);
      const d1 = Math.hypot(a[0] - b[0], a[1] - b[1]);
      if (d0 > 0) zoomAt(d1 / d0, (a[0] + b[0]) / 2, (a[1] + b[1]) / 2);
      isFitAll = false;
      return;
    }
    view.x += e.clientX - prev[0];
    view.y += e.clientY - prev[1];
    isFitAll = false;
    apply();
  });
  const up = e => {
    const wasDrag = drag, target0 = dragTarget;
    pts.delete(e.pointerId);
    if (!pts.size) { drag = null; dragTarget = null; vp.classList.remove('drag'); }
    if (editMode && wasDrag && target0 && Math.hypot(e.clientX - wasDrag.x, e.clientY - wasDrag.y) < 5 &&
        !target0.closest('.el,#inspector,#hud,#minimap,.pf-label,a,button,input')) {
      selectElement(null);
    }
  };
  vp.addEventListener('pointerup', up);
  vp.addEventListener('pointercancel', up);
  vp.addEventListener('wheel', e => {
    e.preventDefault();
    cancelAnim();
    zoomAt(Math.exp(-e.deltaY * .0015), e.clientX, e.clientY);
    isFitAll = false;
  }, {passive: false});
  vp.addEventListener('dblclick', e => {
    if (e.target.closest('#hud,#minimap,a,iframe,button')) return;
    zoomAt(1.6, e.clientX, e.clientY);
  });

  document.getElementById('minimap').addEventListener('pointerdown', e => {
    e.preventDefault();
    cancelAnim();
    const svg = e.currentTarget.querySelector('svg');
    if (!svg) return;
    const pt = svg.createSVGPoint();
    pt.x = e.clientX; pt.y = e.clientY;
    const p = pt.matrixTransform(svg.getScreenCTM().inverse());
    const W = vp.clientWidth, H = vp.clientHeight;
    view.x = W/2 - p.x * view.k;
    view.y = H/2 - p.y * view.k;
    isFitAll = false;
    apply();
  });

  window.addEventListener('keydown', e => {
    const tag = (e.target.tagName || '').toLowerCase();
    const typing = tag === 'input' || tag === 'textarea' || e.target.isContentEditable;
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
      e.preventDefault(); openSearch(); return;
    }
    if (typing) { if (e.key === 'Escape') closeAll(); return; }
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'z') {
      e.preventDefault(); if (e.shiftKey) redo(); else undo(); return;
    }
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'y') {
      e.preventDefault(); redo(); return;
    }
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'd' && editMode) {
      e.preventDefault(); duplicateSelected(); return;
    }
    // Les raccourcis à une touche ne doivent pas voler Ctrl+F, Ctrl+0, Ctrl+1…
    if (e.metaKey || e.ctrlKey || e.altKey) return;
    if (e.key === 'e' || e.key === 'E') { e.preventDefault(); setEditMode(!editMode); return; }
    if (editMode && selected && (e.key === 'Delete' || e.key === 'Backspace')) {
      e.preventDefault(); deleteSelected(); return;
    }
    if (editMode && selected && e.key.startsWith('Arrow')) {
      e.preventDefault();
      const step = e.shiftKey ? 1 : 8;
      nudge(e.key === 'ArrowLeft' ? -step : e.key === 'ArrowRight' ? step : 0,
            e.key === 'ArrowUp' ? -step : e.key === 'ArrowDown' ? step : 0);
      return;
    }
    if (e.key === '/') { e.preventDefault(); openSearch(); return; }
    if (e.key === '?') { e.preventDefault(); openModal('help'); return; }
    if (e.key === 'Escape') {
      if (editMode && selected) { selectElement(null); closeNote(); return; }
      closeAll(); setFilter(null); return;
    }
    if (e.key === '0' || e.key.toLowerCase() === 'f') { e.preventDefault(); fitAll(); return; }
    if (e.key === '+' || e.key === '=') { e.preventDefault(); centerZoom(1.25); return; }
    if (e.key === '-') { e.preventDefault(); centerZoom(1/1.25); return; }
    if (/^[1-9]$/.test(e.key)) {
      const p = D.pages[Number(e.key) - 1];
      if (p) { e.preventDefault(); flyToPage(p.id); }
    }
  });

  window.addEventListener('hashchange', () => {
    if (location.hash) goHash(location.hash, true);
    else fitAll();
  });

  let resizeTimer = null;
  window.addEventListener('resize', () => {
    if (resizeTimer) clearTimeout(resizeTimer);
    resizeTimer = setTimeout(() => {
      if (isFitAll) fitAll(false); else apply();
    }, 150);
  });

  setTimeout(() => document.getElementById('hint').classList.add('hide'), 7000);
}

/* ================= Mode édition ================= */
const EDIT_KEY = 'ziko-canvas-edits-v1';
const BASE_CANVAS = JSON.parse(JSON.stringify(DATA.canvas || D));
const BASE_ANNOT = JSON.parse(JSON.stringify(DATA.annotations || {}));
let EDITS = null;
let editMode = false, editReady = false, selected = null;
let undoStack = [], redoStack = [];
let editSeq = 0;
let pendingImage = null;
let saveTimerE = null, renderTimerE = null;
let pinNodes = new Map();

function emptyEdits() {
  return { elements: {}, removed: [], notes: [], statuses: {}, removedNotes: [], ts: 0, updated: '' };
}
function normalizeEdits(o) {
  const E = emptyEdits();
  if (!o || typeof o !== 'object') return E;
  if (o.elements && typeof o.elements === 'object') E.elements = o.elements;
  if (Array.isArray(o.removed)) E.removed = o.removed.slice();
  if (Array.isArray(o.notes)) E.notes = o.notes.slice();
  if (o.statuses && typeof o.statuses === 'object') E.statuses = {...o.statuses};
  if (Array.isArray(o.removedNotes)) E.removedNotes = o.removedNotes.slice();
  if (Array.isArray(o.order)) E.order = o.order.slice();
  if (typeof o.ts === 'number') E.ts = o.ts;
  if (typeof o.updated === 'string') E.updated = o.updated;
  return E;
}
function loadEdits() {
  const file = normalizeEdits(DATA.edits || {});
  let local = null;
  try { local = JSON.parse(localStorage.getItem(EDIT_KEY) || 'null'); } catch {}
  local = local ? normalizeEdits(local) : null;
  const fileTs = file.ts || 0, localTs = local ? (local.ts || 0) : -1;
  if (local && localTs >= fileTs) return {edits: local, source: 'brouillon local'};
  if (file.ts || Object.keys(file.elements).length || file.notes.length || file.removed.length) return {edits: file, source: 'edits.json'};
  return {edits: emptyEdits(), source: 'aucune modification'};
}
function applyEditsToCanvas() {
  const base = BASE_CANVAS.elements || {};
  D.elements = {};
  for (const [id, e] of Object.entries(base)) D.elements[id] = JSON.parse(JSON.stringify(e));
  D.order = (BASE_CANVAS.order || Object.keys(base)).slice();
  // Les statuts de base sont restaurés : setStatus modifie ANNOT.status en mémoire.
  ANNOT.status = JSON.parse(JSON.stringify(BASE_ANNOT.status || {}));
  for (const [id, patch] of Object.entries(EDITS.elements)) {
    if (!patch || typeof patch !== 'object') continue;
    D.elements[id] = {...(D.elements[id] || {}), ...JSON.parse(JSON.stringify(patch))};
    if (!D.order.includes(id)) D.order.push(id);
  }
  if (EDITS.removed.length) {
    for (const id of EDITS.removed) delete D.elements[id];
    D.order = D.order.filter(id => D.elements[id]);
  }
  if (EDITS.order) {
    const wanted = EDITS.order.filter(id => D.elements[id]);
    const seen = new Set(wanted);
    for (const id of D.order) if (!seen.has(id)) { wanted.push(id); seen.add(id); }
    D.order = wanted;
  }
  rebuildStatusMap();
}
function rebuildStatusMap() {
  STATUS_BY_EL = {};
  for (const [st, ids] of Object.entries(ANNOT.status || {})) {
    for (const id of (ids || [])) STATUS_BY_EL[id] = st;
  }
  for (const [id, st] of Object.entries(EDITS.statuses)) {
    if (st) STATUS_BY_EL[id] = st; else delete STATUS_BY_EL[id];
  }
}
function rebuildCanvas(keep = true) {
  const prev = selected;
  applyEditsToCanvas();
  render();
  selected = (keep && prev && boxes[prev]) ? prev : null;
  updateEditUI();
  renderInspector();
  renderHUD();
  renderFeed();
}
function setEditState(txt) {
  const n = document.getElementById('editState');
  if (n) n.textContent = txt || '—';
}
function saveEdits() {
  EDITS.ts = Date.now();
  EDITS.updated = new Date().toISOString().slice(0, 10);
  try { localStorage.setItem(EDIT_KEY, JSON.stringify(EDITS)); }
  catch { setEditState('trop lourd pour le stockage local'); }
}
function saveSoon() {
  clearTimeout(saveTimerE);
  saveTimerE = setTimeout(saveEdits, 400);
}
function markEdited() {
  setEditState('modifié');
  saveSoon();
}
function snapshot() {
  undoStack.push(JSON.stringify(EDITS));
  if (undoStack.length > 60) undoStack.shift();
  redoStack.length = 0;
  updateHistoryButtons();
}
function updateHistoryButtons() {
  const u = document.getElementById('undoBtn'), r = document.getElementById('redoBtn');
  if (u) u.disabled = !undoStack.length;
  if (r) r.disabled = !redoStack.length;
}
function undo() {
  if (!undoStack.length) return;
  redoStack.push(JSON.stringify(EDITS));
  EDITS = normalizeEdits(JSON.parse(undoStack.pop()));
  saveEdits();
  rebuildCanvas();
  updateHistoryButtons();
  setEditState('annulé');
}
function redo() {
  if (!redoStack.length) return;
  undoStack.push(JSON.stringify(EDITS));
  EDITS = normalizeEdits(JSON.parse(redoStack.pop()));
  saveEdits();
  rebuildCanvas();
  updateHistoryButtons();
  setEditState('rétabli');
}
function setEditMode(on) {
  editMode = !!on;
  if (editMode) document.body.dataset.edit = '1'; else delete document.body.dataset.edit;
  const btn = document.getElementById('editBtn');
  if (btn) btn.setAttribute('aria-pressed', String(editMode));
  const insp = document.getElementById('inspector');
  if (insp) insp.setAttribute('aria-hidden', String(!editMode));
  if (!editMode) { selected = null; closeNote(); }
  updateEditUI();
  renderInspector();
  if (editMode && hudOpen && vp.clientWidth < 1200) {
    hudOpen = false;
    hud.classList.add('closed');
    document.getElementById('hudToggle').textContent = '+';
  }
  apply();
}
function selectElement(id) {
  selected = (id && D.elements[id]) ? id : null;
  updateEditUI();
  renderInspector();
}
function updateEditUI() {
  if (!editReady) return;
  const box = document.getElementById('selBox');
  if (!box) return;
  if (!editMode || !selected || !boxes[selected]) {
    box.classList.remove('on');
  } else {
    const b = boxes[selected];
    box.style.left = (b.x * view.k + view.x) + 'px';
    box.style.top = (b.y * view.k + view.y) + 'px';
    box.style.width = (b.w * view.k) + 'px';
    box.style.height = (b.h * view.k) + 'px';
    box.classList.add('on');
    let tag = box.querySelector('.sel-tag');
    if (!tag) { tag = el('span', 'sel-tag'); box.append(tag); }
    const e = D.elements[selected] || {};
    tag.textContent = e.type || 'élément';
  }
  updatePins();
}
function noteAnchor(note) {
  const b = note.element && boxes[note.element];
  if (b) return {x: b.x + b.w, y: b.y};
  if (!note.page) return null;
  const [ox, oy] = pageOrigin(note.page);
  return {x: (note.x || 0) + ox, y: (note.y || 0) + oy};
}
function updatePins() {
  const wrap = document.getElementById('pins');
  if (!wrap) return;
  const active = new Set(EDITS.notes.map(n => n.id));
  for (const [id, node] of pinNodes) if (!active.has(id)) { node.remove(); pinNodes.delete(id); }
  EDITS.notes.forEach((note, idx) => {
    let pin = pinNodes.get(note.id);
    if (!pin) {
      pin = el('button', 'note-pin');
      pin.type = 'button';
      wrap.append(pin);
      pinNodes.set(note.id, pin);
    }
    pin.textContent = String(idx + 1);
    const a = noteAnchor(note);
    if (!a) { pin.style.display = 'none'; return; }
    const x = a.x * view.k + view.x, y = a.y * view.k + view.y;
    if (x < -50 || y < -50 || x > vp.clientWidth + 50 || y > vp.clientHeight + 50) { pin.style.display = 'none'; return; }
    pin.style.display = '';
    pin.style.left = x + 'px';
    pin.style.top = y + 'px';
    pin.title = plain(note.text).slice(0, 90) || 'Note';
    pin.onclick = ev => {
      ev.stopPropagation();
      if (note.element) selectElement(note.element);
      openNote(note.id);
    };
  });
}
function closeNote() {
  const p = document.getElementById('notePop');
  if (p) p.remove();
}
function openNote(id) {
  const note = EDITS.notes.find(n => n.id === id);
  if (!note) return;
  const a = noteAnchor(note);
  if (!a) return;
  let pop = document.getElementById('notePop');
  if (!pop) { pop = el('div', 'note-pop'); pop.id = 'notePop'; document.getElementById('editLayer').append(pop); }
  pop.innerHTML = '';
  const head = el('div', 'note-head');
  head.append(el('strong', '', 'Note ' + (EDITS.notes.indexOf(note) + 1)));
  const close = el('button', 'mini', '×');
  close.onclick = ev => { ev.stopPropagation(); closeNote(); };
  head.append(close);
  const ta = el('textarea');
  ta.value = note.text || '';
  ta.placeholder = 'Écrire une note…';
  if (editMode) {
    ta.onfocus = () => { if (!ta.dataset.snap) { snapshot(); ta.dataset.snap = '1'; } };
    ta.oninput = () => { note.text = ta.value; markEdited(); };
  } else {
    ta.readOnly = true;
  }
  const meta = el('p', 'muted', (note.date || '') + (note.element ? ' · ' + note.element : ''));
  pop.append(head, ta, meta);
  if (editMode) {
    const del = el('button', 'mini', 'Supprimer');
    del.onclick = ev => {
      ev.stopPropagation();
      snapshot();
      EDITS.removedNotes = [...new Set([...EDITS.removedNotes, note.id])];
      EDITS.notes = EDITS.notes.filter(n => n.id !== note.id);
      markEdited();
      closeNote();
      updatePins();
      renderInspector();
    };
    pop.append(del);
  }
  const x = a.x * view.k + view.x, y = a.y * view.k + view.y;
  pop.style.left = Math.max(8, Math.min(x + 18, vp.clientWidth - 282)) + 'px';
  pop.style.top = Math.max(8, Math.min(y + 10, vp.clientHeight - 210)) + 'px';
}
function addNoteAt(page, x, y) {
  snapshot();
  const note = {
    id: 'note-' + Date.now().toString(36) + '-' + Math.floor(Math.random() * 999),
    page, x, y, element: selected || null, text: '',
    date: new Date().toISOString().slice(0, 10)
  };
  EDITS.notes.push(note);
  markEdited();
  updatePins();
  openNote(note.id);
  renderInspector();
}
function newId() {
  editSeq++;
  return 'ed-' + Date.now().toString(36) + '-' + editSeq;
}
function targetPage() {
  if (selected && D.elements[selected]) return D.elements[selected].page;
  return activePage || (D.pages[0] && D.pages[0].id) || 'p1';
}
function viewCenterLocal(page) {
  const [ox, oy] = pageOrigin(page);
  const wx = (vp.clientWidth / 2 - view.x) / view.k;
  const wy = (vp.clientHeight / 2 - view.y) / view.k;
  return [Math.round(wx - ox), Math.round(wy - oy)];
}
function addElement(kind) {
  if (kind === 'dup') { duplicateSelected(); return; }
  const page = targetPage();
  const [x, y] = viewCenterLocal(page);
  if (kind === 'note') { addNoteAt(page, x, y); return; }
  if (kind === 'image') {
    pendingImage = {mode: 'add', page};
    document.getElementById('imgInput').click();
    return;
  }
  let e = null;
  if (kind === 'text') e = {type: 'text', page, x: x - 160, y: y - 20, text: 'Nouveau texte', size: 'body', wrap: 320};
  else if (kind === 'shape') e = {type: 'shape', page, x: x - 130, y: y - 60, w: 260, h: 120, text: 'Nouvelle carte', color: '#FFE4D6', kind: 'rounded', size: 'small'};
  else if (kind === 'link') e = {type: 'link', page, x: x - 130, y: y - 22, w: 260, h: 44, title: 'Nouveau lien', href: 'https://'};
  if (!e) return;
  snapshot();
  const id = newId();
  EDITS.elements[id] = e;
  D.elements[id] = JSON.parse(JSON.stringify(e));
  D.order.push(id);
  selected = id;
  markEdited();
  render();
  selectElement(id);
  setEditState('élément ajouté');
}
function onImageChosen(ev) {
  const f = ev.target.files && ev.target.files[0];
  ev.target.value = '';
  if (!f) return;
  const reader = new FileReader();
  reader.onload = () => {
    const dataUrl = reader.result;
    const img = new Image();
    img.onload = () => {
      const mode = pendingImage && pendingImage.mode;
      if (mode === 'replace' && pendingImage.id && D.elements[pendingImage.id]) {
        snapshot();
        setF(pendingImage.id, 'src', dataUrl);
        setF(pendingImage.id, 'alt', f.name);
        markEdited();
        render();
        selectElement(pendingImage.id);
      } else {
        const page = (pendingImage && pendingImage.page) || targetPage();
        const max = 520;
        let w = img.naturalWidth || 400, h = img.naturalHeight || 300;
        const s = Math.min(1, max / w);
        w = Math.round(w * s); h = Math.round(h * s);
        const [cx, cy] = viewCenterLocal(page);
        snapshot();
        const id = newId();
        const e = {type: 'image', page, x: Math.round(cx - w / 2), y: Math.round(cy - h / 2), w, h, src: dataUrl, alt: f.name};
        EDITS.elements[id] = e;
        D.elements[id] = JSON.parse(JSON.stringify(e));
        D.order.push(id);
        selected = id;
        markEdited();
        render();
        selectElement(id);
      }
      pendingImage = null;
      if (f.size > 1.6e6) setEditState('image lourde (' + Math.round(f.size / 1e6) + ' Mo)');
    };
    img.onerror = () => { pendingImage = null; setEditState('image illisible'); };
    img.src = dataUrl;
  };
  reader.readAsDataURL(f);
}
function deleteSelected() {
  if (!selected) return;
  snapshot();
  const id = selected;
  const e = D.elements[id];
  // Une note accrochée à l'élément survit à sa suppression : elle repasse en coordonnées de page.
  if (e) {
    const b = boxes[id];
    for (const n of EDITS.notes) {
      if (n.element !== id) continue;
      n.element = null;
      n.page = e.page;
      n.x = Math.round((e.x || 0) + ((b && b.w) || e.w || 0));
      n.y = Math.round(e.y || 0);
    }
  }
  if (BASE_CANVAS.elements && BASE_CANVAS.elements[id]) {
    EDITS.removed = [...new Set([...EDITS.removed, id])];
  }
  delete EDITS.elements[id];
  selected = null;
  markEdited();
  rebuildCanvas(false);
  setEditState('élément supprimé');
}
function duplicateSelected() {
  if (!selected || !D.elements[selected]) return;
  snapshot();
  const src = D.elements[selected];
  const copy = JSON.parse(JSON.stringify(src));
  copy.x = (copy.x || 0) + 24;
  copy.y = (copy.y || 0) + 24;
  const id = newId();
  EDITS.elements[id] = copy;
  D.elements[id] = JSON.parse(JSON.stringify(copy));
  D.order.push(id);
  selected = id;
  markEdited();
  render();
  selectElement(id);
  setEditState('élément dupliqué');
}
function moveZ(dir) {
  if (!selected) return;
  const i = D.order.indexOf(selected);
  if (i < 0) return;
  snapshot();
  const id = selected;
  D.order.splice(i, 1);
  if (dir > 0) D.order.push(id); else D.order.unshift(id);
  EDITS.order = D.order.slice();
  markEdited();
  render();
  selectElement(id);
}
function setF(id, key, val) {
  const e = D.elements[id];
  if (!e) return;
  e[key] = val;
  if (!EDITS.elements[id]) EDITS.elements[id] = {};
  EDITS.elements[id][key] = val;
}
function nudge(dx, dy) {
  const id = selected, e = D.elements[id];
  if (!e) return;
  snapshot();
  const x = (e.x || 0) + dx, y = (e.y || 0) + dy;
  e.x = x; e.y = y;
  if (!EDITS.elements[id]) EDITS.elements[id] = {};
  EDITS.elements[id].x = x; EDITS.elements[id].y = y;
  const b = boxes[id], [ox, oy] = pageOrigin(e.page);
  if (b) {
    b.x = x + ox; b.y = y + oy;
    b.el.style.left = b.x + 'px';
    b.el.style.top = b.y + 'px';
  }
  markEdited();
  updateEditUI();
  renderSoon(200);
  renderInspector();
}
function setStatus(id, st) {
  snapshot();
  if (st) EDITS.statuses[id] = st; else delete EDITS.statuses[id];
  const lists = ANNOT.status || (ANNOT.status = {});
  for (const arr of Object.values(lists)) {
    if (Array.isArray(arr)) {
      const i = arr.indexOf(id);
      if (i >= 0) arr.splice(i, 1);
    }
  }
  if (st) (lists[st] || (lists[st] = [])).push(id);
  rebuildStatusMap();
  markEdited();
  render();
  selectElement(id);
  renderHUD();
}
function renderSoon(ms = 120) {
  clearTimeout(renderTimerE);
  renderTimerE = setTimeout(() => {
    const keep = selected;
    render();
    selected = keep;
    updateEditUI();
  }, ms);
}
function hexOf(c) {
  const v = String(col(c) || '#ffffff');
  if (/^#[0-9a-f]{6}$/i.test(v)) return v;
  if (/^#[0-9a-f]{3}$/i.test(v)) return '#' + v[1] + v[1] + v[2] + v[2] + v[3] + v[3];
  return '#ffffff';
}
function focusSnap(node) {
  let done = false;
  node.addEventListener('focus', () => { if (!done) { snapshot(); done = true; } });
  node.addEventListener('blur', () => { done = false; });
}
function startMove(ev, id) {
  const e0 = D.elements[id], b = boxes[id];
  if (!e0 || !b) return;
  snapshot();
  const [ox, oy] = pageOrigin(e0.page);
  const st = {sx: ev.clientX, sy: ev.clientY, x0: e0.x || 0, y0: e0.y || 0, ox, oy};
  const node = b.el;
  let moved = false;
  const move = ev2 => {
    let dx = (ev2.clientX - st.sx) / view.k, dy = (ev2.clientY - st.sy) / view.k;
    if (!ev2.shiftKey) { dx = Math.round(dx / 8) * 8; dy = Math.round(dy / 8) * 8; }
    if (!moved && !dx && !dy) return;
    moved = true;
    const x = st.x0 + dx, y = st.y0 + dy;
    const e = D.elements[id];
    e.x = x; e.y = y;
    if (!EDITS.elements[id]) EDITS.elements[id] = {};
    EDITS.elements[id].x = x; EDITS.elements[id].y = y;
    node.style.left = (x + st.ox) + 'px';
    node.style.top = (y + st.oy) + 'px';
    boxes[id].x = x + st.ox;
    boxes[id].y = y + st.oy;
    updateEditUI();
  };
  const up = () => {
    window.removeEventListener('pointermove', move);
    if (!moved) { undoStack.pop(); updateHistoryButtons(); return; }
    markEdited();
    render();
    selectElement(id);
  };
  window.addEventListener('pointermove', move);
  window.addEventListener('pointerup', up, {once: true});
}
function startResize(ev, dir) {
  ev.preventDefault();
  ev.stopPropagation();
  if (!selected) return;
  const id = selected, e = D.elements[id], b = boxes[id];
  if (!e || !b) return;
  snapshot();
  const [ox, oy] = pageOrigin(e.page);
  const st = {sx: ev.clientX, sy: ev.clientY, x0: e.x || 0, y0: e.y || 0, w0: b.w, h0: b.h, ox, oy};
  let changed = false;
  const move = ev2 => {
    let dx = (ev2.clientX - st.sx) / view.k, dy = (ev2.clientY - st.sy) / view.k;
    if (!ev2.shiftKey) { dx = Math.round(dx / 4) * 4; dy = Math.round(dy / 4) * 4; }
    let x = st.x0, y = st.y0, w = st.w0, h = st.h0;
    if (dir.includes('e')) w = Math.max(8, st.w0 + dx);
    if (dir.includes('s')) h = Math.max(8, st.h0 + dy);
    if (dir.includes('w')) { w = Math.max(8, st.w0 - dx); x = st.x0 + (st.w0 - w); }
    if (dir.includes('n')) { h = Math.max(8, st.h0 - dy); y = st.y0 + (st.h0 - h); }
    changed = true;
    const el0 = D.elements[id];
    el0.x = x; el0.y = y; el0.w = w; el0.h = h;
    if (!EDITS.elements[id]) EDITS.elements[id] = {};
    Object.assign(EDITS.elements[id], {x, y, w, h});
    const node = boxes[id].el;
    node.style.left = (x + st.ox) + 'px';
    node.style.top = (y + st.oy) + 'px';
    node.style.width = w + 'px';
    node.style.height = h + 'px';
    Object.assign(boxes[id], {x: x + st.ox, y: y + st.oy, w, h});
    updateEditUI();
  };
  const up = () => {
    window.removeEventListener('pointermove', move);
    if (!changed) { undoStack.pop(); updateHistoryButtons(); return; }
    markEdited();
    render();
    selectElement(id);
  };
  window.addEventListener('pointermove', move);
  window.addEventListener('pointerup', up, {once: true});
}
function renderInspector() {
  const body = document.getElementById('inspBody');
  if (!body) return;
  body.innerHTML = '';
  if (!selected || !D.elements[selected]) {
    body.append(el('p', 'muted', 'Sélectionne un élément sur le canvas, ou ajoutes-en un avec les boutons ci-dessus.'));
    const nEl = Object.keys(EDITS.elements).length, nNote = EDITS.notes.length;
    body.append(el('p', 'muted', nEl + ' élément' + (nEl > 1 ? 's' : '') + ' modifié' + (nEl > 1 ? 's' : '') + ' · ' + nNote + ' note' + (nNote > 1 ? 's' : '')));
    return;
  }
  const id = selected, e = D.elements[id], b = boxes[id];
  const title = el('div', 'insp-title');
  title.append(el('strong', '', e.type), el('span', 'pill', id));
  body.append(title);
  const group = name => {
    const g = el('div', 'insp-group');
    if (name) g.append(el('h3', '', name));
    body.append(g);
    return g;
  };
  const mk = (parent, label, node) => {
    const f = el('div', 'fld');
    f.append(el('label', '', label), node);
    parent.append(f);
    return node;
  };
  const num = (key, val, live) => {
    const i = el('input');
    i.type = 'number'; i.step = '1'; i.value = Math.round(val || 0);
    i.onchange = () => { snapshot(); setF(id, key, Number(i.value) || 0); markEdited(); renderSoon(0); };
    return i;
  };

  const geo = group('Position et taille');
  mk(geo, 'x', num('x', e.x || 0));
  mk(geo, 'y', num('y', e.y || 0));
  mk(geo, 'largeur', num('w', e.w != null ? e.w : (b ? b.w : 0)));
  mk(geo, 'hauteur', num('h', e.h != null ? e.h : (b ? b.h : 0)));

  if (['text', 'shape', 'container', 'link'].includes(e.type)) {
    const g = group('Contenu');
    const ta = el('textarea');
    ta.value = e.text != null ? e.text : (e.title || '');
    focusSnap(ta);
    ta.oninput = () => { setF(id, e.type === 'link' ? 'title' : 'text', ta.value); markEdited(); renderSoon(240); };
    mk(g, 'texte', ta);
  }
  if (e.type === 'text') {
    const g = group('Style');
    const s = el('select');
    for (const k of ['small', 'body', 'large', 'title']) s.append(new Option(k, k));
    s.value = e.size || 'body';
    s.onchange = () => { snapshot(); setF(id, 'size', s.value); markEdited(); renderSoon(0); };
    mk(g, 'taille', s);
    const wrap = el('input');
    wrap.type = 'number'; wrap.min = '0'; wrap.step = '20'; wrap.value = e.wrap || 0;
    wrap.onchange = () => { snapshot(); setF(id, 'wrap', Math.max(0, Number(wrap.value) || 0)); markEdited(); renderSoon(0); };
    mk(g, 'largeur texte', wrap);
  }
  if (e.type === 'image') {
    const g = group('Image');
    const src = el('input');
    src.value = e.src || '';
    focusSnap(src);
    src.onchange = () => { setF(id, 'src', src.value.trim()); markEdited(); renderSoon(0); };
    mk(g, 'source', src);
    const pick = el('button', 'mini', 'Choisir un fichier');
    pick.onclick = () => { pendingImage = {mode: 'replace', id}; document.getElementById('imgInput').click(); };
    g.append(pick);
    const alt = el('input');
    alt.value = e.alt || '';
    focusSnap(alt);
    alt.onchange = () => { setF(id, 'alt', alt.value); markEdited(); renderSoon(0); };
    mk(g, 'texte alt', alt);
  }
  if (e.type === 'link') {
    const g = group('Lien');
    const href = el('input');
    href.value = e.href || '';
    focusSnap(href);
    href.onchange = () => { setF(id, 'href', href.value.trim()); markEdited(); renderSoon(0); };
    mk(g, 'adresse', href);
  }
  if (['shape', 'container'].includes(e.type)) {
    const g = group('Apparence');
    const c = el('input');
    c.type = 'color'; c.value = hexOf(e.color);
    c.onchange = () => { snapshot(); setF(id, 'color', c.value); markEdited(); renderSoon(0); };
    mk(g, 'couleur', c);
    const kind = el('select');
    for (const k of ['rounded', 'rect', 'pill', 'ellipse']) kind.append(new Option(k, k));
    kind.value = e.kind || 'rounded';
    kind.onchange = () => { snapshot(); setF(id, 'kind', kind.value); markEdited(); renderSoon(0); };
    mk(g, 'forme', kind);
  }

  const stg = group('Statut');
  const ss = el('select');
  ss.append(new Option('— aucun —', ''));
  for (const [k, v] of Object.entries(LEGEND)) ss.append(new Option(v.label, k));
  ss.value = STATUS_BY_EL[id] || '';
  ss.onchange = () => setStatus(id, ss.value);
  mk(stg, 'état', ss);

  const ag = group('Actions');
  const row = el('div', 'insp-actions');
  const bDup = el('button', '', 'Dupliquer'); bDup.onclick = duplicateSelected;
  const bFront = el('button', '', 'Devant'); bFront.onclick = () => moveZ(1);
  const bBack = el('button', '', 'Derrière'); bBack.onclick = () => moveZ(-1);
  const bDel = el('button', 'danger', 'Supprimer'); bDel.onclick = deleteSelected;
  row.append(bDup, bFront, bBack, bDel);
  ag.append(row);

  const notes = EDITS.notes.filter(n => n.element === id);
  const ng = group('Notes' + (notes.length ? ' · ' + notes.length : ''));
  notes.forEach(n => {
    const b = el('button', 'mini', 'Note ' + (EDITS.notes.indexOf(n) + 1) + ' · ' + (plain(n.text).slice(0, 30) || '(vide)'));
    b.onclick = () => openNote(n.id);
    ng.append(b);
    ng.append(document.createElement('br'));
  });
  const add = el('button', 'mini', '+ Note sur cet élément');
  add.onclick = () => addNoteAt(e.page, e.x || 0, e.y || 0);
  ng.append(add);
}
function exportEdits() {
  const out = {
    _comment: "Couche d'édition du canvas. Générée par le mode Édition ; build.py la fusionne après overrides.json et extrait les images data: dans canvas/images/edits/.",
    updated: new Date().toISOString().slice(0, 10),
    ts: Date.now(),
    elements: EDITS.elements,
    removed: EDITS.removed,
    statuses: EDITS.statuses,
    notes: EDITS.notes,
    removedNotes: EDITS.removedNotes
  };
  if (EDITS.order) out.order = EDITS.order;
  const blob = new Blob([JSON.stringify(out, null, 2) + '\n'], {type: 'application/json'});
  const a = el('a');
  a.href = URL.createObjectURL(blob);
  a.download = 'edits.json';
  document.body.append(a);
  a.click();
  setTimeout(() => { URL.revokeObjectURL(a.href); a.remove(); }, 1000);
  EDITS.ts = out.ts; EDITS.updated = out.updated;
  saveEdits();
  setEditState('exporté · edits.json');
}
function onJsonChosen(ev) {
  const f = ev.target.files && ev.target.files[0];
  ev.target.value = '';
  if (!f) return;
  const reader = new FileReader();
  reader.onload = () => {
    try {
      EDITS = normalizeEdits(JSON.parse(reader.result));
      selected = null;
      saveEdits();
      rebuildCanvas(false);
      setEditState('importé · ' + f.name);
    } catch {
      setEditState('fichier illisible');
    }
  };
  reader.readAsText(f);
}
function resetEdits() {
  if (!confirm('Effacer le brouillon local et revenir à la version générée ? Le fichier edits.json du dossier n\'est pas modifié.')) return;
  EDITS = emptyEdits();
  try { localStorage.removeItem(EDIT_KEY); } catch {}
  selected = null;
  closeNote();
  rebuildCanvas(false);
  setEditState('réinitialisé');
  updateHistoryButtons();
}
function buildSelectionHandles() {
  const box = document.getElementById('selBox');
  if (!box) return;
  for (const dir of ['n', 's', 'e', 'w', 'ne', 'nw', 'se', 'sw']) {
    const h = el('div', 'sel-handle');
    h.dataset.dir = dir;
    h.addEventListener('pointerdown', ev => startResize(ev, dir));
    box.append(h);
  }
}
function bindEditUI() {
  document.querySelectorAll('[data-add]').forEach(b => {
    b.onclick = () => {
      const k = b.dataset.add;
      if (k === 'dup') duplicateSelected(); else addElement(k);
    };
  });
  document.getElementById('undoBtn').onclick = undo;
  document.getElementById('redoBtn').onclick = redo;
  document.getElementById('exportBtn').onclick = exportEdits;
  document.getElementById('importBtn').onclick = () => document.getElementById('jsonInput').click();
  document.getElementById('resetBtn').onclick = resetEdits;
  document.getElementById('inspClose').onclick = () => setEditMode(false);
  document.getElementById('imgInput').onchange = onImageChosen;
  document.getElementById('jsonInput').onchange = onJsonChosen;
  world.addEventListener('pointerdown', e => {
    if (!editMode || e.button !== 0) return;
    const node = e.target.closest('.el');
    if (!node) return;
    e.preventDefault();
    e.stopPropagation();
    const id = node.dataset.id;
    selectElement(id);
    startMove(e, id);
  });
  world.addEventListener('click', e => {
    if (editMode && e.target.closest('a')) e.preventDefault();
  }, true);
}
function initEdit() {
  const res = loadEdits();
  EDITS = res.edits;
  applyEditsToCanvas();
  editReady = true;
  buildSelectionHandles();
  bindEditUI();
  setEditState(res.source);
  updateHistoryButtons();
}

initEdit();
renderTabs();
renderHUD();
renderJournal();
renderFresh();
render();
renderFeed();
initEvents();

const initialHash = location.hash;
if (initialHash && goHash(initialHash, false)) {
  // deep link
} else if (restoreView()) {
  isFitAll = false;
  apply();
} else {
  fitAll(false);
}

if (window.innerWidth <= 720 && !initialHash) {
  const hasSaved = (() => { try { return !!localStorage.getItem('ziko-canvas-view'); } catch { return false; } })();
  if (!hasSaved) document.getElementById('feed').classList.add('open');
}
</script>
</body>
</html>
"""


def load_json(name: str, default):
    path = HERE / name
    if not path.exists():
        return default
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        print(f"{name} illisible ({exc}) : valeur par défaut utilisée")
        return default


def apply_overrides(canvas: dict, overrides: dict) -> None:
    """Applique les correctifs durables à l'export, sans modifier canvas.json."""
    pages = canvas.setdefault("pages", [])
    known_pages = {p.get("id") for p in pages}
    for page in (overrides.get("pages") or []):
        if page.get("id") not in known_pages:
            pages.append(page)
            known_pages.add(page.get("id"))
    elements = canvas.setdefault("elements", {})
    order = canvas.setdefault("order", [])
    for eid, href in (overrides.get("links") or {}).items():
        if eid in elements:
            elements[eid]["href"] = href
    for eid, patch in (overrides.get("elements") or {}).items():
        elements.setdefault(eid, {}).update(patch)
        if eid not in order:
            order.append(eid)


def materialize_images(edits: dict) -> bool:
    """Extrait les images data: des éléments édités dans canvas/images/edits/."""
    out_dir = HERE / "images" / "edits"
    changed = False
    for element in (edits.get("elements") or {}).values():
        if not isinstance(element, dict):
            continue
        src = element.get("src")
        match = re.match(r"^data:image/([a-zA-Z0-9.+-]+);base64,(.+)$", src or "", re.S)
        if not match:
            continue
        ext = {"jpeg": "jpg", "svg+xml": "svg", "x-icon": "ico"}.get(match.group(1), match.group(1))
        try:
            raw = base64.b64decode(match.group(2))
        except ValueError:
            continue
        digest = hashlib.sha1(raw).hexdigest()[:12]
        out_dir.mkdir(parents=True, exist_ok=True)
        target = out_dir / f"{digest}.{ext}"
        if not target.exists():
            target.write_bytes(raw)
        element["src"] = f"images/edits/{digest}.{ext}"
        changed = True
    return changed


def apply_edits(canvas: dict, edits: dict, annotations: dict) -> None:
    """Applique la couche d'édition (edits.json) après overrides.json."""
    elements = canvas.setdefault("elements", {})
    order = canvas.setdefault("order", [])
    for eid, patch in (edits.get("elements") or {}).items():
        if not isinstance(patch, dict):
            continue
        elements.setdefault(eid, {}).update(patch)
        if eid not in order:
            order.append(eid)
    for eid in (edits.get("removed") or []):
        elements.pop(eid, None)
    if edits.get("removed"):
        removed = set(edits["removed"])
        order[:] = [eid for eid in order if eid not in removed]
    if edits.get("order"):
        wanted = [eid for eid in edits["order"] if eid in elements]
        seen = set(wanted)
        for eid in order:
            if eid in elements and eid not in seen:
                wanted.append(eid)
                seen.add(eid)
        order[:] = wanted
    status = annotations.setdefault("status", {})
    for eid, st in (edits.get("statuses") or {}).items():
        for ids in status.values():
            if isinstance(ids, list) and eid in ids:
                ids.remove(eid)
        if st:
            status.setdefault(st, []).append(eid)


def enrich_status_from_repo(status: dict) -> dict:
    """Enrichit status.json avec les vraies métriques mesurées dans le dépôt (zéro dérive manuelle)."""
    enriched = copy.deepcopy(status)
    migrations = len(list((REPO / "supabase" / "migrations").glob("*.sql")))
    edge_fns = len(list((REPO / "supabase" / "functions").glob("*/index.ts")))
    workflows = len(list((REPO / ".github" / "workflows").glob("*.yml")))
    test_files = len(list((REPO / "composeApp" / "src").glob("*Test/**/*.kt")))

    live_areas = {
        "Migrations": {"label": "Migrations", "done": migrations, "total": migrations, "color": "#0E9594"},
        "Fonctions Edge": {"label": "Fonctions Edge", "done": edge_fns, "total": edge_fns, "color": "#0E9594"},
        "CI": {"label": "CI", "done": workflows, "total": workflows, "color": "#2F6F8F"},
        "Suites de tests": {"label": "Suites de tests", "done": test_files, "total": test_files, "color": "#5B6FA8"},
    }

    areas = list(enriched.get("areas") or [])
    seen = set()
    updated_areas = []
    for area in areas:
        label = area.get("label")
        if label in live_areas:
            updated_areas.append(live_areas[label])
            seen.add(label)
        else:
            updated_areas.append(area)
    for label, entry in live_areas.items():
        if label not in seen:
            updated_areas.append(entry)
    enriched["areas"] = updated_areas

    try:
        git_date = subprocess.check_output(
            ["git", "-C", str(REPO), "log", "-1", "--format=%cs"],
            text=True,
            stderr=subprocess.DEVNULL,
        ).strip()
        if git_date and git_date > str(enriched.get("updated") or ""):
            enriched["updated"] = git_date
    except (OSError, subprocess.CalledProcessError):
        pass

    return enriched


def main() -> None:
    canvas = load_json("canvas.json", {"title": "Canvas Ziko", "pages": [], "order": [], "elements": {}})
    layout = load_json("layout.json", {})
    status = enrich_status_from_repo(load_json("status.json", {}))
    annotations = load_json("annotations.json", {})
    overrides = load_json("overrides.json", {})
    apply_overrides(canvas, overrides)

    edits = load_json("edits.json", {})
    if edits:
        if materialize_images(edits):
            (HERE / "edits.json").write_text(
                json.dumps(edits, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
            )

    # Le navigateur applique lui-même edits.json : le payload garde le canvas de base,
    # pour que « Réinitialiser » et l'import restent cohérents.
    preview = copy.deepcopy(canvas)
    preview_annotations = copy.deepcopy(annotations)
    if edits:
        apply_edits(preview, edits, preview_annotations)

    payload = {
        "canvas": canvas,
        "edits": edits,
        "layout": layout,
        "status": status,
        "annotations": annotations,
    }
    data = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).replace("</", "<\\/")
    html = TEMPLATE.replace("__DATA__", data)
    (HERE / "index.html").write_text(html, encoding="utf-8")

    annotated = sum(len(v) for v in (annotations.get("status") or {}).values())
    edited = len(edits.get("elements") or {})
    notes = len(edits.get("notes") or [])
    extra = f", {edited} édités, {notes} notes" if edits else ""
    print(
        f"index.html : {len(preview.get('elements', {}))} éléments, "
        f"{len(canvas.get('pages', []))} pages, {annotated} statuts{extra}"
    )


if __name__ == "__main__":
    main()
