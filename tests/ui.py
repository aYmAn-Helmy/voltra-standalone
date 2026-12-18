from playwright.sync_api import sync_playwright
import pathlib
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=__import__('os').environ['CHROME'],args=['--no-sandbox','--disable-gpu'])
 for width in [390,320,430]:
  t=b.new_page(viewport={'width':width,'height':844},device_scale_factor=2 if width==390 else 1)
  t.on("pageerror", lambda x: print(x))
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
 t=b.new_page(viewport={'width':390,'height':820})
 t.on("pageerror",lambda x: print(x))
 t.add_init_script("window.log=[];window.Voltra={send:x=>window.log.push(JSON.parse(x))}")
 t.set_default_timeout(1800)
 t.goto(pathlib.Path('assets/home.html').resolve().as_uri())
 t.evaluate("init({devices:[{name:'غرفة المعيشة',ip:'192.168.0.5'}],labels:{},light:false})")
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
 t.locator('.nav button').last.click();t.locator('.row').last.click();t.locator('.btn').last.click()
 assert t.evaluate('log[3].a')=='stock'
 t.evaluate("go('factory')");t.locator('#suffix').fill('1234567');t.locator('.btn').first.click()
 assert t.evaluate('log[4].factory')
 t.evaluate("go('credentials')");t.locator('#ssid').fill('test');t.locator('#pass').fill('test1234');t.locator('.btn').click()
 assert t.evaluate("log[5].a")=='join' and not t.locator('#pass').input_value()
 print('Bridge messaging and responsive tests passed')
