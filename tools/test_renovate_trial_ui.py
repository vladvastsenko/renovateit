import re, subprocess as sp, time, xml.etree.ElementTree as ET
def adb(*args, check=True):
    return sp.run(["adb",*args],check=check,capture_output=True).stdout
def nodes():
    for _ in range(5):
        adb("shell","rm","-f","/sdcard/reno-trial-ui.xml",check=False)
        adb("shell","uiautomator","dump","/sdcard/reno-trial-ui.xml",check=False)
        raw=adb("exec-out","cat","/sdcard/reno-trial-ui.xml",check=False)
        try:
            actual=list(ET.fromstring(raw).iter("node"))
            if actual:return actual
        except ET.ParseError: pass
        time.sleep(0.5)
    return []
def find(label,timeout=24,optional=False):
    deadline=time.monotonic()+timeout
    labels=[]
    while time.monotonic()<deadline:
        ui=nodes()
        labels=[n.attrib.get(k) for n in ui for k in ("text","content-desc") if n.attrib.get(k)]
        for n in ui:
            if any(label in (n.attrib.get(k) or "").split("\n") for k in ("text","content-desc")):
                return n
        time.sleep(.5)
    if not optional:raise RuntimeError(f"No {label}: {labels}")
def tap(n):
    x1,y1,x2,y2=map(int,re.findall(r"\d+",n.attrib["bounds"]))
    adb("shell","input","tap",str((x1+x2)//2),str((y1+y2)//2))
first=find("Continue",16,True)
if first is not None:tap(first)
find("What are we renovating today?",30)
tap(find("All features are free. Premium removes advertising."))
start=find("Start 7-day Premium trial")
assert start.attrib.get("enabled")=="true", "The emulator has no validated network for the real start button"
tap(start)
find("Premium trial: days left 7")
prefs=adb("shell","run-as","fi.vladi.renovateit","cat","shared_prefs/renovateit_installation_trial.xml")
row=ET.fromstring(prefs)
assert any(n.get("name")=="started" and int(n.get("value","0"))>0 for n in row), "User click did not persist trial"
print("Actual Android Premium dialog started the 7-day trial and wrote the independent local entitlement")
