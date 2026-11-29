const fs = require('fs');
const path = require('path');
const root = path.resolve(__dirname, '..');
const data = require('./translations.json');
const names = 'settings,tagline,setup,almost,connected,install,connect,openSettings,recognition,enable,skip,openAmazon,ready,guide,copy,copied,playing,paused,privacy,support,share,clear,done,cancel'.split(',');
const bodyNames = 'subtitle,installBody,accessConsent,restricted,metadataBody,metadataConsent,amazonBody,readyBody,voiceNote,helpBody,supportBody,reportWarning,cleared,noRequest,noActivity,limited,beta,free'.split(',');
const escape = s => s.replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;').replaceAll("'", "\\'").replaceAll('"','\\"').replaceAll('\n','\\n');
for (const [lang, row] of Object.entries(data)) {
 const labels = row[0].split('|'), bodies = row[1];
 if (labels.length !== names.length || bodies.length !== bodyNames.length) throw Error(lang + ': incomplete translation');
 const t = Object.fromEntries([...names.map((n,i)=>[n,labels[i]]), ...bodyNames.map((n,i)=>[n,bodies[i]])]);
 const values = {
 app_name:'Music Bridge',access_label:'Music Bridge · '+t.connect,car_help:t.guide,car_subtitle:row[2],settings_title:t.settings,settings_action:t.settings,
 hero_title:t.tagline,hero_subtitle:t.subtitle,hero_route:'AMAZON MUSIC  /  ANDROID AUTO',status_setup:t.setup,status_almost:t.almost,status_ready:t.connected,
 install_title:t.install,install_body:t.installBody,install_action:t.install,access_title:t.connect,access_body:t.accessConsent.split('\n')[0],access_action:t.connect,
 access_explanation_title:t.connect,access_explanation:t.accessConsent,access_restricted:t.restricted,access_open:t.openSettings,
 metadata_title:t.recognition,metadata_body:t.metadataBody,metadata_action:t.recognition,metadata_skip:t.skip,metadata_consent_title:t.recognition+'?',
 metadata_consent:t.metadataConsent,metadata_allow:t.enable,metadata_setting:t.recognition,metadata_setting_body:t.metadataBody,
 amazon_title:t.openAmazon,amazon_body:t.amazonBody,amazon_action:t.openAmazon,ready_title:t.ready,ready_body:t.readyBody,ready_limited:t.limited,ready_action:t.guide,
 voice_label:t.guide,voice_phrase:row[2],voice_note:t.voiceNote,copy_phrase:t.copy,copied:t.copied,now_label:'AMAZON MUSIC',now_playing:t.playing,now_paused:t.paused,now_other:t.connected,
 beta_note:t.beta,settings_caption:'Music Bridge %1$s · '+t.free,quick_help:t.guide,help_body:t.helpBody,privacy_project:t.privacy,
 support_title:t.support,support_action:t.support,support_body:t.supportBody,share_report:t.share,report_warning:t.reportWarning,clear_report:t.clear,cleared:t.cleared,
 no_request:t.noRequest,close:t.done,cancel:t.cancel,no_activity:t.noActivity,
 error_request:t.limited,error_identification:t.limited,error_amazon:t.amazonBody,error_lookup:t.limited,
 request_amazon:'Amazon Music'
 };
 const dir=path.join(root,'app/src/main/res/values-'+lang); fs.mkdirSync(dir,{recursive:true});
 fs.writeFileSync(path.join(dir,'strings.xml'),'<resources>\n'+Object.entries(values).map(([k,v])=>'    <string name="'+k+'">'+escape(v)+'</string>').join('\n')+'\n</resources>\n');
 const debugDir=path.join(root,'app/src/debug/res/values-'+lang); fs.mkdirSync(debugDir,{recursive:true});
 fs.writeFileSync(path.join(debugDir,'strings.xml'),'<resources><string name="app_name">Music Bridge Preview</string></resources>\n');
}
console.log('Generated '+Object.keys(data).length+' complete locale files.');
