"""Keeps a phone open for a tester who is elsewhere: takes its touches from one branch and leaves what the screen shows on another.
Only the few moves below are known; anything else is refused. The way of looking at the screen is mobile-agent-testers' (MIT, Pierre Raffalli)."""
import json, os, re, shutil, subprocess, sys, time
from pathlib import Path
WHO = os.environ["WHO"]; TOKEN = os.environ.pop("TOKEN"); REPO = os.environ["GITHUB_REPOSITORY"]; URL = f"https://github.com/{REPO}.git"
PKG = "com.imjeex.masar"; os.environ["APP_ID"] = PKG; SCREEN = ".mat/scripts/android/screen.py"; TYPE = ".mat/scripts/android/type.py"
IN = f"testers-in-{WHO}"; OUT = f"testers-out-{WHO}"; END = time.time() + 95 * 60; KEYS = {"back": "4", "home": "3", "enter": "66", "recents": "187", "del": "67"}
def run(*a, t=90): r = subprocess.run(a, capture_output=True, timeout=t); return (r.stdout + r.stderr).decode("utf-8", "replace").strip()
def sh(*a, t=90): return run("adb", "shell", *a, t=t)
def boot():
    run("adb", "wait-for-device", t=300)
    if sh("getprop", "persist.sys.locale") != "ar-SA":
        run("adb", "root"); time.sleep(3); run("adb", "wait-for-device", t=300); sh("setprop persist.sys.locale ar-SA; setprop persist.sys.timezone Asia/Riyadh; setprop ctl.restart zygote"); time.sleep(12); run("adb", "wait-for-device", t=300)
        for _ in range(80):
            if sh("getprop", "sys.boot_completed") == "1": break
            time.sleep(3)
    time.sleep(15); log = run("adb", "install", "-r", "app.apk", t=400); sh("settings", "put", "system", "font_scale", os.environ["FONT"]); sh("settings", "put", "secure", "show_ime_with_hard_keyboard", "1")
    sh("mkdir", "-p", "/sdcard/Download"); run("adb", "push", "app/src/androidTest/assets/sample_ar.pdf", "/sdcard/Download/kitab.pdf"); run("adb", "push", "tools/testers/jabal.epub", "/sdcard/Download/jabal.epub")
    sh("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", "file:///sdcard/Download/kitab.pdf"); sh("monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1"); time.sleep(6); run("adb", "logcat", "-c"); return log
def num(x):
    if not re.fullmatch(r"\d{1,5}", x): raise ValueError("a number is needed: " + x)
    return x
def do(c, res):
    w = c.split(); m = w[0]
    if m == "tap": sh("input", "tap", num(w[1]), num(w[2])); time.sleep(1.2)
    elif m == "long": sh("input", "swipe", num(w[1]), num(w[2]), num(w[1]), num(w[2]), "900"); time.sleep(1.2)
    elif m == "swipe": sh("input", "swipe", *[num(x) for x in w[1:6]]); time.sleep(1.2)
    elif m == "drag": sh("input", "draganddrop", *[num(x) for x in w[1:6]]); time.sleep(1.2)
    elif m == "type": return run(sys.executable, TYPE, c[5:])
    elif m == "key": sh("input", "keyevent", KEYS[w[1]]); time.sleep(1.2)
    elif m == "wait": time.sleep(min(60, int(num(w[1]))))
    elif m == "restart": sh("am", "force-stop", PKG); sh("monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1"); time.sleep(5)
    elif m == "theme": sh("cmd", "uimode", "night", "yes" if w[1] == "dark" else "no"); time.sleep(2)
    elif m == "shade": sh("cmd", "statusbar", "expand-notifications" if w[1] == "open" else "collapse"); time.sleep(1.5)
    elif m == "shot": return run(sys.executable, SCREEN, str(res), num(w[1]))
    elif m == "diag": return "\n".join([run("adb", "devices"), run("sh", "-c", "ps aux | grep -c [q]emu-system; free -m | head -2; sudo dmesg | tail -8"), run("sh", "-c", "grep -vE 'chatty' log.txt | tail -60 | cut -c1-220"), run("sh", "-c", "grep -E 'FATAL|F DEBUG|F libc|lowmemorykiller|am_crash|SIGABRT|SIGSEGV|GLES|RenderEngine' log.txt | tail -30 | cut -c1-220")])
    else: return "not known: " + m
    return "ok"
def push(res):
    a = lambda *x: subprocess.run(["git", "-C", str(res), *x], capture_output=True, timeout=120)
    shutil.rmtree(res / ".git", ignore_errors=True); a("init", "-q"); a("checkout", "-q", "-b", OUT); a("add", "-A"); a("-c", "user.name=ci", "-c", "user.email=ci@users.noreply.github.com", "commit", "-qm", "out")
    for _ in range(4):
        if a("push", "-qf", f"https://x-access-token:{TOKEN}@github.com/{REPO}.git", OUT).returncode == 0: return
        time.sleep(3)
    print("not pushed")
def answer(seq, lines, res): (res / "out.json").write_text(json.dumps({"run": os.environ["GITHUB_RUN_ID"], "seq": seq, "log": lines}, ensure_ascii=False)); push(res); print("answered", seq, flush=True)
def asked():
    if subprocess.run(["git", "fetch", "-q", "--depth", "1", URL, f"+{IN}:refs/in"], capture_output=True, timeout=60).returncode: return None
    r = subprocess.run(["git", "show", "refs/in:in.json"], capture_output=True)
    try: return json.loads(r.stdout)
    except ValueError: return None
def fresh(): r = Path("res"); shutil.rmtree(r, ignore_errors=True); r.mkdir(); return r
first = boot(); subprocess.Popen("adb logcat -v time > log.txt", shell=True); r = fresh(); out = [first, do("shot 1", r)]; run_id = os.environ["GITHUB_RUN_ID"]; answer(0, out, r); done = 0; last = time.time()
while time.time() < END and time.time() - last < 25 * 60:
    q = asked()
    if not q or q.get("run") != run_id or q["seq"] <= done: time.sleep(1.5); continue
    r = fresh(); out = []; stop = False
    for c in q["moves"][:12]:
        if c == "end": stop = True; break
        try: out.append(f"> {c}\n{do(c, r)}")
        except Exception as e: out.append(f"> {c}\nnot done: {e!r}")
    done = q["seq"]; last = time.time(); answer(done, out, r)
    if stop: break
