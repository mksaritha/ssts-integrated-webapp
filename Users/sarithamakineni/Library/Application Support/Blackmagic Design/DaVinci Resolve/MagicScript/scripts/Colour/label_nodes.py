# MagicScript script: set or clear the label of one node on every timeline clip.
MANIFEST = {
    "id": "label_nodes",
    "name": "Label nodes on clips",
    "category": "Colour",
    "keywords": "node label rename grade colour",
    "needs": "timeline",
    "destructive": True,
    "warning": "Overwrites the existing label on that node. Set label to blank to clear it.",
    "description": "Sets the label of one node on every clip in the timeline, optionally filtered by video track.",
    "variables": [
        {"id": "tracks", "label": "Video tracks (blank = all)", "type": "text", "default": ""},
        {"id": "node", "label": "Node index", "type": "int", "default": 1, "min": 1, "max": 50},
        {"id": "label", "label": "New label (blank = clear)", "type": "text", "default": ""},
        {"id": "dry_run", "label": "Report current labels only", "type": "bool", "default": False},
    ],
}

def run(ctx):
    L, v = ctx.lib, ctx.vars
    tl = ctx.require_timeline()
    node = int(v.get("node") or 1)
    label = (v.get("label") or "").strip()
    tracks = L.parse_int_list(v.get("tracks")) or None
    targets = L.video_items(tl, tracks)
    if not targets:
        return f"No video clips on '{tl.GetName()}'"
    changed = failed = 0
    for i in targets:
        g = i.GetNodeGraph()
        if not g:
            failed += 1
            continue
        if v.get("dry_run"):
            ctx.log(f"  {i.GetName()}: node {node} label = {g.GetNodeLabel(node)!r}")
            continue
        if L.ok(g.SetNodeLabel(node, label)):
            changed += 1
            ctx.log(f"  {i.GetName()}: node {node} -> {label!r}")
        else:
            failed += 1
            ctx.log(f"  {i.GetName()}: SetNodeLabel FAILED (bad node index?)")
    if not v.get("dry_run"):
        ctx.save()
    return (f"Read labels on {len(targets)} clips" if v.get("dry_run")
            else f"Label set on {changed} of {len(targets)} clips ({failed} failed)")
