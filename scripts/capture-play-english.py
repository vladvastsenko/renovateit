import pathlib, re, struct, subprocess as sp, time, xml.etree.ElementTree as ET
out=pathlib.Path("screens"); out.mkdir()
diag=pathlib.Path("qa-ui"); diag.mkdir()
def adb(*args, check=True): return sp.run(["adb",*args],check=check,capture_output=True).stdout
def elements():
    for _ in range(7):
        adb("shell","rm","-f","/sdcard/reno-ui.xml",check=False)
        adb("shell","uiautomator","dump","/sdcard/reno-ui.xml",check=False)
        raw=adb("exec-out","cat","/sdcard/reno-ui.xml",check=False)
        (diag/"last.xml").write_bytes(raw)
        try:
            nodes=list(ET.fromstring(raw).iter("node"))
            if nodes: return nodes
        except ET.ParseError:
            pass
        time.sleep(0.7)
    return []
def click_node(n):
    x1,y1,x2,y2=map(int,re.findall(r"\d+",n.attrib["bounds"]))
    adb("shell","input","tap",str((x1+x2)//2),str((y1+y2)//2))
    time.sleep(0.7)
def tap(pattern,tries=3,mandatory=True):
    for _ in range(tries):
        nodes=elements()
        for n in nodes:
            if any(re.search(pattern,n.get(k,""), re.I) for k in ("text","content-desc")):
                click_node(n)
                return True
        time.sleep(0.8)
    if mandatory:
        raise RuntimeError(f"No {pattern}: {[n.get('text') for n in nodes if n.get('text')]}")
    return False
def shot(name, pattern):
    labels=[]
    for _ in range(7):
        nodes=elements()
        labels=[n.get("text","") for n in nodes if n.get("text")]
        if any(re.search(pattern,v,re.I) for v in labels): break
        time.sleep(0.7)
    else: raise RuntimeError(f"No screenshot state {pattern}: {labels}")
    assert not any(re.search(r"Publisher Test Ads|Test advertisement|Premium is active|DEVELOPER_TEST",v,re.I) for v in labels), labels
    (diag/(name+".txt")).write_text("\n".join(labels))
    img=adb("exec-out","screencap","-p")
    assert img.startswith(b"\x89PNG") and struct.unpack(">II",img[16:24])==(1080,1920), "unexpected PNG geometry"
    (out/(name+".png")).write_bytes(img)
time.sleep(3)
tap(r"^Continue$",tries=2,mandatory=False)
shot("01-renovation-types",r"What are we renovating today|Bathroom")
tap(r"^Bathroom$")
shot("02-dimensions",r"Confirm dimensions")
for idx,value in enumerate(("350","280","250")):
    nodes=[n for n in elements() if n.get("class")=="android.widget.EditText"]
    if idx>=len(nodes): raise RuntimeError("Missing dimension field "+str(idx))
    click_node(nodes[idx]); adb("shell","input","text",value)
    keyboard=adb("shell","dumpsys","input_method").decode(errors="replace")
    if re.search(r"mInputShown=true|mShowRequested=true",keyboard): adb("shell","input","keyevent","4",check=False)
    time.sleep(0.4)
shot("02-dimensions",r"Confirm dimensions|Net floor area")
def scroll_tap(pattern,limit=5):
    for _ in range(limit):
        if tap(pattern,tries=1,mandatory=False): return True
        adb("shell","input","swipe","500","1450","500","570","350")
        time.sleep(0.3)
    raise RuntimeError("Not found after scroll: "+pattern)
scroll_tap(r"^Choose finishes$")
shot("03-surface-plan",r"Net floor area|Renovation steps|Tap a wall")
scroll_tap(r"^Floor$")
scroll_tap(r"^Tiles$")
for _ in range(3):
    if any(re.search(r"Tile width|Tile length|Tile height|Tiles calculator|^Tiles$",n.get("text",""),re.I) for n in elements()): break
    time.sleep(.8)
shot("04-tile-settings",r"Tile width|Tile length|Tile height|Tiles calculator|^Tiles$")
