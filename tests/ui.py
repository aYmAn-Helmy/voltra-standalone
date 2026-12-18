from playwright.sync_api import sync_playwright
import pathlib
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=__import__('os').environ['CHROME'],args=['--no-sandbox','--disable-gpu'])
 for width in [390,320,430]:
  t=b.new_page(viewport={'width':width,'height':844},device_scale_factor=2 if width==390 else 1)
  t.on("pageerror", lambda x: print('ERROR',x))
  t.goto(pathlib.Path('assets/home.html').resolve().as_uri())
  def check(name):
   assert t.evaluate('document.documentElement.scrollWidth<=innerWidth'),name
   if width==390:t.screenshot(path='out/'+name+'.png')
  check('home')
  t.locator('.link').last.click(timeout=1600)
  check('dash')
  t.locator('.switch').first.click();assert t.locator('.live').count()==2
  t.locator('.switch').first.click();t.locator('.info').first.click();t.locator('#sheet button').first.click()
  t.locator('.nav button').nth(2).click();check('energy')
  t.locator('.nav button').nth(3).click();t.locator('.row').first.click();t.locator('.nav button').nth(1).click();check('light')
  t.evaluate('exit()')
  for name in ['factory','setup','ip','fallback','credentials','firm']:t.evaluate("go('"+name+"')");check(name)
  t.close()
 t=b.new_page(viewport={'width':390,'height':820},device_scale_factor=2)
 t.on("pageerror",lambda x: print('ERROR',x))
 t.add_init_script("window.log=[];window.Voltra={send:x=>window.log.push(JSON.parse(x))}")
 t.set_default_timeout(1800)
 t.goto(pathlib.Path('assets/home.html').resolve().as_uri())
 t.evaluate("init({devices:[{name:'غرفة المعيشة',ip:'192.168.0.5'}],labels:{},light:false})")
 assert t.evaluate("log[0].a")=="discover"
 t.evaluate("progress(0,253);found({name:'غرفة المعيشة',mac:'AABBCCDDEE01',version:'2.1.2',ip:'192.168.0.5',running:3,watts:142500},{});found({name:'المكتب',mac:'AABBCCDDEE02',version:'2.1.1',ip:'192.168.0.90',running:1,watts:4200},{});progress(253,253)")
 assert t.evaluate('list.length')==2
 t.screenshot(path='out/discovery.png')
 t.evaluate("beginFind();found({name:'غرفة المعيشة',mac:'AABBCCDDEE01',version:'2.1.2',ip:'192.168.0.24',running:3,watts:142500},{'192.168.0.24_0':{name:'TV',icon:'tv'}});progress(253,253)")
 assert t.evaluate("list.length===2&&list[0].ip==='192.168.0.24'&&custom['192.168.0.24_0'].icon==='tv'")
 t.evaluate('log.length=0')
 t.locator('.btn').first.click()
 assert t.evaluate("log[0].a")=='open'
 t.evaluate("sim();showDevice('192.168.0.5','2.1.2',d,'dash')")
 t.locator('.info').first.click();t.locator('#label').fill('شاشة جديدة');t.locator('#glyph').select_option('tv');t.locator('article .btn').click()
 assert t.evaluate("log[1].a")=='label'
 t.locator('.switch').first.click()
 assert t.evaluate('log[2]')==dict(a='relay',i=0,on=False)
 t.evaluate("offline()")
 assert t.locator('.switch').first.is_disabled()
 t.evaluate("sample(d)")
 t.locator('.nav button').last.click();t.locator('.row').last.click();t.locator('.btn.red').click()
 assert t.evaluate('log[3].a')=='stock'
 t.evaluate("go('factory')");t.select_option('#firstVersion','2.1.1');t.locator('#suffix').fill('1234567');t.locator('.btn').first.click()
 assert t.evaluate('log[4].factory') and t.evaluate('log[4].target')=='2.1.1'
 t.evaluate("go('credentials')");t.locator('#ssid').fill('test');t.locator('#pass').fill('test1234');t.locator('.btn').last.click()
 assert t.evaluate("log[5].a")=='join' and not t.locator('#pass').input_value()
 print('Bridge messaging and responsive tests passed')
 t.evaluate("init({devices:[],labels:{},light:false});sim();go('settings')")
 t.evaluate("clearTimeout(timer);$('toast').textContent='';window.scrollTo(0,0)");t.screenshot(path='out/settings.png')
 t.locator('.shortcuts button').first.click()
 t.locator('.link').last.click()
 t.select_option('#repeat','2')
 t.locator('#day0').check()
 t.locator('#day4').check()
 t.locator('#at').fill('18:35')
 t.select_option('#channel','2')
 t.select_option('#onOff','1')
 t.locator('article .btn').click()
 t.locator('.btn').last.click()
 assert t.evaluate("cfg.schedule_hex.slice(0,16)")=='78005b0482110201'
 t.evaluate("clearTimeout(timer);$('toast').textContent='';window.scrollTo(0,0)");t.screenshot(path='out/schedules.png')
 t.evaluate("tool('timers')")
 assert t.locator('#tm2').is_disabled()
 t.fill('#tm0','75');t.locator('.btn').last.click()
 assert t.evaluate("cfg.timer_minutes[0]")==75
 t.evaluate("clearTimeout(timer);$('toast').textContent='';window.scrollTo(0,0)");t.screenshot(path='out/timers.png')
 t.evaluate("tool('protect')")
 t.fill('#lim1','7.5');t.fill('#lim2','1300');t.locator('.btn').last.click()
 assert t.evaluate('cfg.protection.current')==7500
 t.evaluate("clearTimeout(timer);$('toast').textContent='';window.scrollTo(0,0)");t.screenshot(path='out/protect.png')
 t.evaluate("tool('locks')")
 t.locator('#l1').check();t.locator('.btn').last.click()
 assert t.evaluate("cfg.button_lock")==2
 for k in ['names','network','mqtt','logs','firm','locks','schedules','timers','protect']:
  t.evaluate("tool('"+k+"')")
  for w in [320,390,430]:
   t.set_viewport_size({'width':w,'height':820})
   assert t.evaluate('document.documentElement.scrollWidth<=innerWidth'),k
 t.evaluate("demo=false;tool('protect')")
 assert t.evaluate('log.at(-1).a')=='config'
 t.evaluate("loaded('protect',cfg,st)")
 t.fill('#lim2','900');t.locator('.btn').last.click()
 assert t.evaluate('log.at(-1).patch.protection.power')==900
 assert t.evaluate('log.at(-1).base.protection.power')==1300
 print('PASS configuration pages, schedule bytes, timer exclusion, protection, lock and commit payload')
 t.evaluate("demo=true;tool('names')")
 t.fill('#titleName','مشترك الصالة')
 t.locator('.btn').last.click();assert t.evaluate('cfg.device')=='مشترك الصالة'
 t.evaluate("tool('mqtt')")
 t.fill('#host','192.168.1.55');t.locator('#mqon').check()
 t.locator('.btn').last.click()
 assert t.evaluate('cfg.enabled&&cfg.broker')=='192.168.1.55'
 t.evaluate("tool('network');networks([{ssid_hex:'486f6d65',rssi:-30}])")
 t.select_option('#aps','Home');assert t.input_value('#ssid')=='Home'
 t.evaluate("tool('schedules')")
 t.evaluate("flip(0);storeRules()")
 assert t.evaluate("cfg.schedule_hex.slice(8,10)")=='02'
 t.evaluate("removeRule(0);storeRules();tool('timers')")
 assert not t.locator('#tm2').is_disabled()
 assert t.evaluate("parseHex(packHex(-330,table)).zone")==-330
 t.evaluate("tool('logs');note('event')")
 assert 'event' in t.inner_text('#events')
 print('PASS name changes, MQTT, network list, rule disable/delete, negative offset and event log')

 t.evaluate("demo=false;ver='2.1.2';go('firm')")
 t.evaluate("clearTimeout(timer);$('toast').textContent='';window.scrollTo(0,0)")
 t.set_viewport_size({'width':390,'height':820})
 t.screenshot(path='out/versions.png')
 t.locator('.btn').first.click()
 assert t.evaluate('log.at(-1)')==dict(a='update',target='2.1.1')
 t.evaluate("ver='2.1.1';go('firm')")
 t.locator('.btn').first.click()
 assert t.evaluate('log.at(-1)')==dict(a='update',target='2.1.2')
 t.evaluate("go('fallback')")
 t.select_option('#exportVersion','2.1.1')
 t.locator('.btn').first.click()
 assert t.evaluate('log.at(-1)')==dict(a='export',target='2.1.1')
 print('PASS discovery, changed address, multiple strips, 2.1.1 first install, export, switch in both directions')
