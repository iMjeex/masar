import re,sys,xml.etree.ElementTree as E
D='/tmp/lucide/package/icons/'
names=sys.argv[1:]
mirror={'list','undo-2','list-checks'}
def g(e,k,d=0): return float(e.get(k,d))
def f(x): return ('%.3f'%x).rstrip('0').rstrip('.')
def path(e):
    t=e.tag.split('}')[1]
    if t=='path':
        d=e.get('d'); m=re.match(r'm\s*(-?(?:\d*\.\d+|\d+))[ ,]*(-?(?:\d*\.\d+|\d+))(.*)$',d,re.S)
        if not m: return d
        rest=m[3].strip()      # numbers right after a relative move are relative lines
        return f"M{m[1]} {m[2]}"+(('l' if re.match(r'[-\d.]',rest) else '')+rest)
    if t=='circle' or t=='ellipse':
        cx,cy=g(e,'cx'),g(e,'cy'); rx=g(e,'r') if t=='circle' else g(e,'rx'); ry=g(e,'r') if t=='circle' else g(e,'ry')
        return f"M{f(cx-rx)} {f(cy)}a{f(rx)} {f(ry)} 0 1 0 {f(2*rx)} 0a{f(rx)} {f(ry)} 0 1 0 {f(-2*rx)} 0z"
    if t=='line': return f"M{f(g(e,'x1'))} {f(g(e,'y1'))}L{f(g(e,'x2'))} {f(g(e,'y2'))}"
    if t in('polyline','polygon'):
        p=re.split(r'[ ,]+',e.get('points').strip()); return 'M'+' L'.join(p[i]+' '+p[i+1] for i in range(0,len(p),2))+('z' if t=='polygon' else '')
    if t=='rect':
        x,y,w,h=g(e,'x'),g(e,'y'),g(e,'width'),g(e,'height'); r=g(e,'rx',e.get('ry',0))
        if r==0: return f"M{f(x)} {f(y)}h{f(w)}v{f(h)}h{f(-w)}z"
        a=f"a{f(r)} {f(r)} 0 0 1 "
        return f"M{f(x+r)} {f(y)}h{f(w-2*r)}{a}{f(r)} {f(r)}v{f(h-2*r)}{a}{f(-r)} {f(r)}h{f(-(w-2*r))}{a}{f(-r)} {f(-r)}v{f(-(h-2*r))}{a}{f(r)} {f(-r)}z"
    raise Exception(t)
print('''package com.imjeex.masar.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The app's one icon set: Lucide (ISC licence), drawn with the 1.8 stroke. Made by tools/icons.py. */
object Icons {
    private fun make(d: String, mirror: Boolean = false) = lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f, autoMirror = mirror)
            .addPath(addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .build()
    }
''')
for n in names:
    r=E.parse(D+n+'.svg').getroot(); d=' '.join(path(e) for e in r)
    k=''.join(w.capitalize() for w in n.split('-'))
    print(f'    val {k} by make("{d}"{", mirror = true" if n in mirror else ""})')
print('}')
