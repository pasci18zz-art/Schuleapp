# Nur zur Fehlersuche: schaltet je Variante ein neues Teil aus.
import sys
B='app/src/main/java/de/schulplaner/'
def ed(p,a,b,n=1):
    s=open(B+p).read(); assert a in s,(p,a); open(B+p,'w').write(s.replace(a,b,n))
v=sys.argv[1]
if v=='ringe': ed('ui/today/HomeLayout.kt','HomeTile.entries.map { TileConf(it, it.phoneSpan) }','HomeTile.entries.map { TileConf(it, it.phoneSpan, it != HomeTile.RINGS) }')
if v=='abzeichen': ed('ui/AppRoot.kt','de.schulplaner.ui.progress.BadgeWatcher(Modifier.align(Alignment.TopCenter))','')
if v=='verlauf': ed('ui/progress/ProgressParts.kt','Brush.sweepGradient(0f to cols.first, 0.92f to cols.second, 1f to cols.first)','Brush.linearGradient(listOf(cols.first, cols.second))')
if v=='leisten': ed('ui/theme/Theme.kt','if (!view.isInEditMode) {','if (false) {')
if v=='titel': ed('ui/components/Glass.kt','it.hasVisualOverflow && fit > 0.56f','false')
if v=='hintergrund': ed('ui/components/Glass.kt','fun orb(color: Color, x: Float, y: Float, r: Float) {','fun orb(color: Color, x: Float, y: Float, r: Float) {\n                        if (r > 0f) return')
if v=='schatten':
    for p in ['ui/components/Glass.kt','ui/today/DailyTasks.kt']: ed(p,'0.dp else 7.dp','0.dp else 1.5.dp')
