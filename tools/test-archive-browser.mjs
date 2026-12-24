import {execFileSync} from 'node:child_process';
import {mkdtempSync, readFileSync, rmSync, writeFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {pathToFileURL} from 'node:url';
import assert from 'node:assert/strict';

async function exercise(){
  function ok(value,message){if(!value)throw Error(message)}
  const get=id=>document.getElementById(id);
  const key=(key,extra={})=>(document.activeElement||document.body).dispatchEvent(
    new KeyboardEvent('keydown',{key,bubbles:true,cancelable:true,...extra}));
  const text=(el,value)=>{el.value=value;el.dispatchEvent(new Event('input',{bubbles:true}))};
  const query=get('query'),src=get('source'),palette=get('palette'),out=get('out');
  const drop=(el,...files)=>{
    const transfer=new DataTransfer();
    files.forEach(f=>transfer.items.add(f));
    const send=type=>el.dispatchEvent(new DragEvent(type,{dataTransfer:transfer,bubbles:true,cancelable:true}));
    ok(!send('dragover')&&el.classList.contains('dragging'),'drag feedback');
    ok(!send('drop')&&!el.classList.contains('dragging'),'drop must not navigate');
  };
  const wait=async test=>{
    for(let i=0;i<100;i++){if(test())return;await new Promise(r=>setTimeout(r,20))}
    throw Error('timeout waiting for browser state');
  };
  try{
    ok(matchMedia('(prefers-reduced-motion: reduce)').matches,'reduced motion flag');
    get('date').value='2032-03-12';
    const csv=new File(['任务名称,截止时间\n读书,2032-03-12\n读书,2032-03-13\n读书,2032-03-12'],'tasks.csv');
    drop(src,csv);
    await wait(()=>!get('save').disabled);
    const counts=[...document.querySelectorAll('#results strong')];
    ok(counts.map(x=>x.textContent).join()==='2,0,1,0','counts');
    ok(getComputedStyle(counts[0]).animationName==='none','reduced motion');
    const initial=src.value;
    drop(src,csv,csv);
    ok(get('warn').textContent.includes('一个文件')&&src.value===initial,'multiple files');
    drop(src,new File(['test'],'bad.exe'));
    ok(src.value===initial&&get('warn').textContent.includes('JSON'),'file type');
    window.confirm=()=>false;
    get('clear').click();
    drop(src,new File(['替换'],'sample.txt'));
    ok(src.value===initial,'cancel keeps draft');
    window.confirm=()=>true;
    drop(src,new File(['{broken'],'bad.json'));
    await wait(()=>get('warn').textContent.includes('原输入已保留'));
    ok(src.value===initial,'malformed JSON');
    key('k',{ctrlKey:true});
    ok(palette.open&&document.activeElement===query,'open and focus');
    key('ArrowUp');
    ok(query.getAttribute('aria-activedescendant')==='op-'+(get('commands').childElementCount-1),'wrap');
    key('ArrowDown');
    ok(query.getAttribute('aria-activedescendant')==='op-0','next');
    text(query,'暂无匹配');key('Enter');
    ok(palette.open&&!query.hasAttribute('aria-activedescendant'),'empty results');
    text(query,'查看 清洗');
    key('Enter',{isComposing:true});
    ok(palette.open,'IME commit');
    key('Enter');
    ok(!palette.open&&JSON.parse(out.textContent).tasks.length===2,'switch mode via keyboard');
    get('shortcuts').click();key('Escape');
    ok(!palette.open,'escape');
    drop(src,csv);text(src,'重点：刚写的新内容');
    await new Promise(r=>setTimeout(r,100));
    ok(src.value.includes('刚写')&&get('save').disabled,'late file read');
    key('Enter',{metaKey:true});
    ok(!get('save').disabled,'keyboard review');
    get('clear').click();get('shortcuts').click();text(query,'下载');
    ok(!get('commands').querySelector('[role=option]')&&get('results').hidden&&get('save').disabled,'stale export');
    ok(document.documentElement.scrollWidth<=innerWidth,'mobile overflow');
    document.body.dataset.test='pass';
  }catch(e){document.body.dataset.failure=e.message}
}

const dir=mkdtempSync(join(tmpdir(),'grow-archive-'));
try{
  const page=readFileSync(new URL('../index.html',import.meta.url),'utf8');
  const path=join(dir,'check.html');
  writeFileSync(path,page.replace('</html>','<script>('+exercise.toString()+')()</script></html>'));
  const output=execFileSync('google-chrome',[
    '--headless','--disable-background-networking','--no-first-run','--force-prefers-reduced-motion',
    '--user-data-dir='+dir,'--window-size=390,844','--virtual-time-budget=5500','--dump-dom',pathToFileURL(path).href
  ],{encoding:'utf8',timeout:30000,stdio:['ignore','pipe','pipe']});
  assert.ok(/<body[^>]*data-test="pass"/.test(output),output.match(/<body[^>]*>/)?.[0]||'No document');
  console.log('ARCHIVE_BROWSER_OK');
}finally{rmSync(dir,{recursive:true,force:true})}
