#include "settings.h"
#include <assert.h>
#include <stdio.h>
#include <string.h>
int main(void){
 unsigned char buf[2048],again[2048];mttl_settings s;
 size_t n=fread(buf,1,sizeof(buf),stdin);
 assert(mttl_settings_unpack(buf,n,&s));
 assert(strcmp(s.device,"غرفة المعيشة")==0 && !strcmp(s.channel[1],"جهاز"));
 assert(!strcmp(s.mqtt_password,"test-only")&&s.port==1883&&s.mqtt_enabled);
 assert(s.schedule.timezone==120&&s.button_lock==2);
 mttl_schedule_rule r=s.schedule.rules[0];
 assert(r.minute==1115&&r.mode==130&&r.day==17&&r.channel==2&&r.on==1);
 assert(s.timer_minutes[0]==75&&s.timer_minutes[3]==1440);
 assert(s.protection.current_ma==7500&&s.protection.power_w==1300&&s.protection.temperature_c==85);
 assert(mttl_settings_pack(&s,again,sizeof(again))==n&&!memcmp(buf,again,n));
 puts("PASS firmware decoded and re-encoded Android payload byte for byte");
}
