#!/usr/bin/env python3
"""
trim_snap_to_beats.py — DaVinci Resolve 21.1 "magic" beat-snap helper.

Places a beat grid as timeline markers over the span occupied by your
image/video clips, and reports per-clip whether its start lands on a beat and
what frame it should snap to.

Resolve Python API limitations (honest, up front):
  * There is NO beat-detection API. Supply the tempo (BPM) or explicit beats.
  * There is NO SetStart/SetEnd on TimelineItem, so this script CANNOT
    automatically trim/reposition clips. It draws beat markers (your visual
    guide) and prints a per-clip snap report. Apply the trims manually using
    the markers, or on the Cut page.

Run: from the Resolve Script Editor, or via the `run_script` MCP action which
pre-injects `resolve` and `project`. Edit BEAT_CONFIG below to match your music.
"""

# ---------------------------------------------------------------------------
# CONFIG — edit to match your timeline's music
# ---------------------------------------------------------------------------
BEAT_CONFIG = {
    # Beat source: 'bpm' | 'explicit' | 'every'
    'mode': 'bpm',
    # Beats per minute (mode == 'bpm')
    'bpm': 120.0,
    # Timeline frame where beat 1 lands (mode == 'bpm')
    'start_frame': 1,
    # Explicit beat frame numbers (mode == 'explicit')
    'beats': [1, 25, 49, 73, 97],
    # Grid every N frames (mode == 'every')
    'every': 24,
    # Hard cap on timeline end (0 = timeline end frame)
    'end_frame': 0,
    # Video tracks to scan: 0 = all video tracks, else 1-based track number
    'tracks': 0,
    # Timeline marker color for beats
    'beat_color': 'Yellow',
    # Clear previously placed beat markers first
    'clear_existing': True,
    # Custom-data tag so our markers can be found/cleared later
    'tag': 'BEAT_SNAP',
    # Only place beat markers within [min_clip_start - pad, max_clip_end + pad]
    # (keeps marker count small so Resolve stays responsive). 0 = whole timeline.
    'marker_pad': 60,
    # Max beat markers to draw (safety cap). Set high enough to cover the
    # clip-span grid without subsampling, or 0 to disable the cap.
    'max_markers': 700,
}


def _get_resolve_project():
    try:  # run_script / Script Editor inject these as bare globals
        return resolve, project
    except NameError:
        import DaVinciResolveScript as dvr  # standalone Resolve script editor
        r = dvr.scriptapp('Resolve')
        return r, r.GetProjectManager().GetCurrentProject()


def _fps(tl):
    s = tl.GetSettings() or {}
    try:
        return float(s.get('timelineFrameRate', 24))
    except (TypeError, ValueError):
        return 24.0


def _end_frame(tl, cfg):
    if cfg['end_frame'] and int(cfg['end_frame']) > 0:
        return int(cfg['end_frame'])
    ef = tl.GetEndFrame()
    return int(ef) if ef else 1000


def compute_beats(cfg, fps, end_frame):
    mode = cfg['mode']
    if mode == 'bpm':
        bpm = float(cfg['bpm'])
        if bpm <= 0:
            raise ValueError('bpm must be > 0')
        fpb = (60.0 / bpm) * fps
        f = float(int(cfg['start_frame']))
        beats = []
        while f <= end_frame:
            beats.append(int(round(f)))
            f += fpb
        return beats
    if mode == 'explicit':
        return [int(b) for b in cfg['beats'] if 0 < int(b) <= end_frame]
    n = int(cfg['every'])
    if n <= 0:
        raise ValueError('every must be > 0')
    return list(range(n, end_frame + 1, n))


def _clip_start_frame(it):
    try:
        return int(it.GetStart())
    except Exception:
        return None


def _video_tracks(tl, cfg):
    count = tl.GetTrackCount('video') or 0
    if cfg['tracks']:
        t = int(cfg['tracks'])
        return [t] if 1 <= t <= count else []
    return list(range(1, count + 1))


def collect_clips(tl, cfg):
    clips = []
    for tr in _video_tracks(tl, cfg):
        for it in (tl.GetItemListInTrack('video', tr) or []):
            if it.GetType() not in ('video', 'generator', 'title'):
                continue
            st = _clip_start_frame(it)
            if st is None:
                continue
            clips.append({
                'track': tr, 'item': it, 'name': it.GetName() or 'Untitled',
                'start': st, 'end': st + int(it.GetDuration() or 0),
                'dur': int(it.GetDuration() or 0), 'type': it.GetType(),
            })
    return clips


def beats_in_span(beats, clips, cfg):
    if not clips:
        return beats
    if cfg['marker_pad'] and cfg['marker_pad'] > 0:
        lo = min(c['start'] for c in clips) - int(cfg['marker_pad'])
        hi = max(c['end'] for c in clips) + int(cfg['marker_pad'])
    else:
        lo, hi = beats[0] if beats else 0, beats[-1] if beats else 0
    span = [b for b in beats if lo <= b <= hi]
    cap = int(cfg['max_markers'])
    if cap > 0 and len(span) > cap:
        # evenly subsample to the cap
        step = max(1, len(span) // cap)
        span = span[::step][:cap]
    return span


def place_beat_markers(tl, beats, cfg):
    if cfg['clear_existing']:
        try:
            tl.DeleteMarkersByColor(cfg['beat_color'])
        except Exception:
            pass
        try:
            tl.DeleteMarkerByCustomData(cfg['tag'])
        except Exception:
            pass
    drawn = 0
    for i, fr in enumerate(beats, 1):
        if tl.AddMarker(fr, cfg['beat_color'], 'Beat %d' % i, 'beat', 1, cfg['tag']):
            drawn += 1
    return drawn


def scan_clips(clips, beats):
    bs = sorted(beats)
    report = []
    for c in clips:
        st = c['start']
        nearest = min(bs, key=lambda b: abs(b - st)) if bs else None
        off = (st - nearest) if nearest is not None else None
        report.append(dict(
            track=c['track'], name=c['name'], start=st, end=c['end'],
            dur=c['dur'], nearest=nearest, off=off,
            onbeat=(off == 0), snap=(nearest if off else st),
            type=c['type'],
        ))
    return report


def mark_clip_starts(tl, report, cfg):
    tag = cfg['tag'] + ':CLIP'
    try:
        tl.DeleteMarkerByCustomData(tag)
    except Exception:
        pass
    for r in report:
        col = 'Green' if r['onbeat'] else 'Red'
        note = 'on-beat' if r['onbeat'] else 'snap %d' % r['snap']
        tl.AddMarker(r['start'], col, 'Clip %d' % r['track'], note, 1, tag)


def main(cfg):
    resolve, project = _get_resolve_project()
    tl = project.GetCurrentTimeline()
    if tl is None:
        raise RuntimeError('No current timeline. Open a timeline in Resolve first.')

    fps = _fps(tl)
    end_frame = _end_frame(tl, cfg)
    beats = compute_beats(cfg, fps, end_frame)
    clips = collect_clips(tl, cfg)
    span_beats = beats_in_span(beats, clips, cfg)
    drawn = place_beat_markers(tl, span_beats, cfg)
    report = scan_clips(clips, span_beats)
    mark_clip_starts(tl, report, cfg)

    lines = []
    lines.append('=== Beat Snap Report ===')
    lines.append('Timeline: %s | fps: %.3f | end frame: %d' % (
        tl.GetName(), fps, end_frame))
    lines.append('Beat mode: %s | bpm: %s | span beats drawn: %d/%d' % (
        cfg['mode'], cfg.get('bpm'), drawn, len(beats)))
    lines.append('Clip span: %d -> %d  (pad %d)' % (
        (min(c['start'] for c in clips) if clips else 0),
        (max(c['end'] for c in clips) if clips else 0),
        cfg['marker_pad']))
    lines.append('Beat frames (first 12): %s' %
                 ', '.join(str(b) for b in span_beats[:12]))
    lines.append('')
    lines.append('Clips scanned: %d' % len(report))
    on = sum(1 for r in report if r['onbeat'])
    off = len(report) - on
    lines.append('On-beat: %d | Off-beat: %d' % (on, off))
    lines.append('')
    lines.append('%-6s %-26s %-8s %-7s %-10s %-9s %-9s %-6s' % (
        'Track', 'Name', 'Start', 'Dur', 'NearestBeat', 'Offset', 'SnapTo', 'Status'))
    for r in report:
        lines.append('%-6s %-26s %-8s %-7s %-10s %-9s %-9s %-6s' % (
            r['track'],
            (r['name'][:24] + '..') if len(r['name']) > 26 else r['name'],
            r['start'], r['dur'],
            r['nearest'] if r['nearest'] is not None else '-',
            r['off'] if r['off'] is not None else '-',
            r['snap'], 'ON' if r['onbeat'] else 'OFF'))
    lines.append('')
    lines.append('Yellow markers = beat grid (drawn across the clip span).')
    lines.append('Green clip-start markers = on beat. Red clip-start markers = off beat;')
    lines.append('  snap to the SnapTo frame (nearest beat).')
    lines.append('NOTE: Resolve Python API has no SetStart/SetEnd, so apply the')
    lines.append('trim/snap manually using these markers as your guide.')

    result = '\n'.join(lines)
    print(result)
    return {
        'beats': span_beats, 'fps': fps, 'end_frame': end_frame,
        'markers_drawn': drawn, 'total_beats': len(beats),
        'clips': report, 'on_beat': on, 'off_beat': off, 'report': result,
    }


try:
    result = main(BEAT_CONFIG)
except Exception as exc:
    print('ERROR:', repr(exc))
    raise
