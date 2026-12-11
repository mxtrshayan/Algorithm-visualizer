'use strict';
(() => {
  const $ = (id) => document.getElementById(id);
  const base = document.body.dataset.base;
  const state = { catalog: [], algorithm: 'bubble', dataset: [42,18,64,31,53,12,76,27,45,68,35,58], source: 'manual input', execution: null, executionId: null, executionStatus: 'Ready', index: 0, playbackStarted: false, playing: false, timer: null, pollTimer: null, stopping: false, view: 'bars', input: 'manual', prepared: null, request: 0, abort: null, loading: false, barNodes: [], treeKey: '', hiddenCurves: new Set(), toastTimer: null };
  const colors = {constant:'#a3a5b2', logarithmic:'#65af98', linear:'#78a9d7', linearithmic:'#a48add', quadratic:'#e6a253'};
  const curveLabels = {constant:'O(1)',logarithmic:'O(log n)',linear:'O(n)',linearithmic:'O(n log n)',quadratic:'O(n²)'};
  const icon = (name) => `<svg aria-hidden="true"><use href="#i-${name}"/></svg>`;
  function text(id,value) { $(id).textContent = value; }
  function treeCaption() {return state.algorithm==='heap'?'MAX HEAP · CURRENT ARRAY':state.algorithm==='binary'?'BINARY SEARCH · DECISION TREE':state.algorithm==='merge'?'MERGE SORT · SPLIT AND MERGE TREE':'QUICK SORT · RECURSION AND PARTITIONS';}
  function toast(message) { clearTimeout(state.toastTimer);text('toast',message);$('toast').hidden=false;state.toastTimer=setTimeout(()=>$('toast').hidden=true,3200); }
  function error(id,message) { text(id,message || '');$(id).hidden=!message; }
  async function api(path,body,signal) {
    const response=await fetch(`${base}/api/${path}`,{method:body?'POST':'GET',body,signal,headers:body instanceof URLSearchParams ? {'Content-Type':'application/x-www-form-urlencoded;charset=UTF-8'} : {}});
    let data;try {data=await response.json();} catch {throw new Error('The Java server returned an unreadable response. Check the server log and retry.');}
    if(!response.ok) throw new Error(data.error || 'The request failed. Please try again.');return data;
  }
  const definition=()=>state.catalog.find(a=>a.id===state.algorithm);
  function setTheme(dark) {document.documentElement.dataset.theme=dark?'dark':'light';$('theme-toggle').setAttribute('aria-label',dark?'Switch to light theme':'Switch to dark theme');try{localStorage.setItem('algo-theme',dark?'dark':'light');}catch{}}
  try {setTheme(localStorage.getItem('algo-theme')==='dark');}catch{}
  $('theme-toggle').addEventListener('click',()=>setTheme(document.documentElement.dataset.theme!=='dark'));
  function setupCatalog() {
    for(const a of state.catalog) {
      const button=document.createElement('button');button.dataset.algorithm=a.id;button.textContent=a.name;
      const tag=document.createElement('small');tag.textContent=a.average;button.append(tag);
      button.addEventListener('click',()=>selectAlgorithm(a.id));$(a.search?'searching-nav':'sorting-nav').append(button);
    }
  }
  function updateDefinition() {
    const a=definition();text('algorithm-name',a.name);text('algorithm-description',a.description);
    text('algorithm-badge',a.search ? (a.id==='binary'?'SORTED INPUT REQUIRED':'SEQUENTIAL SEARCH') : a.stable?'STABLE SORT':'UNSTABLE SORT');
    document.querySelectorAll('[data-algorithm]').forEach(b=>{const on=b.dataset.algorithm===a.id;b.classList.toggle('active',on);b.setAttribute('aria-current',on?'true':'false');});
    $('search-controls').hidden=!a.search;text('binary-note',a.id==='binary'?'Ascending order is required and validated in Java.':'Find the first occurrence of your target.');
    $('pseudocode').replaceChildren(...a.pseudocode.map(line=>{const li=document.createElement('li');li.textContent=line;return li;}));
    const hasTree=['merge','quick','heap','binary'].includes(a.id);$('tree-tab').disabled=!hasTree;text('tree-label',a.id==='heap'?'Heap':a.id==='binary'?'Decision tree':'Recursion');
    if(!hasTree && state.view==='tree') setView('bars');
    else if(state.view==='tree')text('canvas-caption',treeCaption());
    for(const [id,key] of [['best-complexity','best'],['average-complexity','average'],['worst-complexity','worst'],['space-complexity','space']]) {text(id,a[key]);$(id).classList.toggle('long',a[key].length>14);}
    $('use-result').hidden=a.search;
  }
  function updateDatasetPreview() {
    text('dataset-meta',`${state.dataset.length} values · ${state.source}`);text('size-caption',`n = ${state.dataset.length}`);
    $('dataset-preview').replaceChildren(...state.dataset.map(v=>{const s=document.createElement('span');s.textContent=v;return s;}));
  }
  async function selectAlgorithm(id) {if(state.algorithm===id && state.execution)return;state.algorithm=id;updateDefinition();await execute();}
  function clearAnalysis() {text('case-label','Awaiting execution');text('observed-complexity','—');text('case-explanation','Choose a valid dataset to see the behavior of this execution.');text('execution-time','—');text('timing-note','');text('metric-note','');$('growth-chart').replaceChildren();$('growth-legend').replaceChildren();}
  async function execute() {
    pause();const version=++state.request;if(state.abort)state.abort.abort();state.abort=new AbortController();
    clearTimeout(state.pollTimer);state.execution=null;state.executionId=null;state.executionStatus='Running';state.stopping=false;state.index=0;state.playbackStarted=false;state.loading=true;state.treeKey='';$('tree-svg').replaceChildren();clearAnalysis();error('error-banner','');
    document.body.classList.add('loading');$('export').disabled=true;$('report-button').hidden=true;$('partial-report-button').hidden=true;$('failure-report-button').hidden=true;$('stop-execution').hidden=true;$('use-result').disabled=true;render();
    try {
      const result=await api('start',new URLSearchParams({algorithm:state.algorithm,data:state.dataset.join(','),target:$('target').value}),state.abort.signal);
      if(version!==state.request)return;
      state.executionId=result.executionId;state.execution={...result,events:result.events||[],tree:result.tree||[]};state.executionStatus=result.status;state.index=0;
      $('stop-execution').hidden=false;$('export').disabled=false;$('use-result').disabled=true;
      state.loading=false;document.body.classList.remove('loading');render();pollExecution(state.executionId,version);
    } catch(ex) {
      if(ex.name!=='AbortError' && version===state.request){state.executionStatus='Failed';error('error-banner',ex.message);}
      if(version===state.request){state.loading=false;document.body.classList.remove('loading');render();}
    }
  }
  async function pollExecution(executionId,version) {
    if(version!==state.request || !state.executionId)return;
    try {
      const url=`${base}/api/poll?executionId=${encodeURIComponent(executionId)}&from=${state.execution.events.length}`;
      const response=await fetch(url,{cache:'no-store',signal:state.abort?.signal});
      const update=await response.json();if(!response.ok)throw new Error(update.error||'Unable to read the execution trace.');
      if(version!==state.request || state.executionId!==executionId)return;
      state.execution.events.push(...(update.events||[]));
      Object.assign(state.execution,{status:update.status,currentArray:update.currentArray,output:update.output,metrics:update.metrics,tree:update.tree||[],executionMicros:update.executionMicros,analysis:update.analysis,errorDetails:update.errorDetails,lastOperation:update.lastOperation,foundIndex:update.foundIndex});
      state.executionStatus=update.status;render();
      if(update.status==='Completed'){
        updateAnalysis();$('stop-execution').hidden=true;$('use-result').disabled=definition().search;
      } else if(update.status==='Stopped') {
        $('stop-execution').hidden=true;$('export').disabled=false;
      } else if(update.status==='Failed') {
        $('stop-execution').hidden=true;$('export').disabled=false;
        error('error-banner',`Execution failed: ${update.errorDetails||'The algorithm could not complete.'}`);
      } else {
        state.pollTimer=setTimeout(()=>pollExecution(executionId,version),120);
      }
    } catch(ex) {
      if(ex.name!=='AbortError' && version===state.request) {
        error('error-banner',ex.message);
        state.pollTimer=setTimeout(()=>pollExecution(executionId,version),500);
      }
    }
  }
  function pause() {state.playing=false;clearTimeout(state.timer);state.timer=null;updatePlayButton();}
  function updatePlayButton() {
    const finished=state.executionStatus!=='Running'&&state.execution&&state.index>=state.execution.events.length-1;
    const label=state.playing?'Pause':finished?'Replay':state.index>0?'Resume':'Play';
    $('play').innerHTML=icon(state.playing?'pause':'play')+`<span>${label}</span>`;$('play').setAttribute('aria-label',label);
    const caption=state.loading?'Running':state.executionStatus==='Running'?'Running':
      state.executionStatus==='Completed'&&!state.playbackStarted?'Completed · Play to report':
      state.executionStatus==='Completed'&&state.index<state.execution.events.length-1?'Completed · playback in progress':
      state.executionStatus==='Completed'?'Completed':state.executionStatus==='Stopped'?'Stopped':state.executionStatus==='Failed'?'Failed':'Ready to explore';
    $('execution-status').dataset.status=state.executionStatus.toLowerCase();
    $('execution-status').replaceChildren(Object.assign(document.createElement('span'),{}),document.createTextNode(caption));
    $('stop-execution').hidden=state.executionStatus!=='Running' || state.loading;
    $('stop-execution').disabled=state.stopping;
  }
  function updateReportControls() {
    for(const id of ['report-button','partial-report-button','failure-report-button']) {
      $(id).hidden=true;$(id).disabled=true;
    }
    const event=state.execution?.events[state.index];
    if(!state.playbackStarted || !event || state.loading)return;
    if(state.executionStatus==='Failed') {
      $('failure-report-button').hidden=false;$('failure-report-button').disabled=false;return;
    }
    if(state.executionStatus==='Stopped') {
      $('partial-report-label').textContent='Generate Partial Report';
      $('partial-report-button').hidden=false;$('partial-report-button').disabled=false;return;
    }
    if(state.executionStatus==='Completed' && state.index===state.execution.events.length-1 && event.type==='complete') {
      $('report-button').hidden=false;$('report-button').disabled=false;return;
    }
    if(state.executionStatus==='Running' || state.executionStatus==='Completed') {
      $('partial-report-label').textContent='Generate Progress Report';
      $('partial-report-button').hidden=false;$('partial-report-button').disabled=false;
    }
  }
  function schedule() {if(!state.playing)return;state.timer=setTimeout(()=>{if(!state.playing)return;if(state.index<state.execution.events.length-1){state.index++;render();schedule();}else if(state.executionStatus==='Running')schedule();else pause();},650/Number($('speed').value));}
  function play() {if(!state.execution || state.loading)return;if(state.playing){pause();return;}if(state.executionStatus!=='Running'&&state.index>=state.execution.events.length-1)state.index=0;state.playbackStarted=true;state.playing=true;render();schedule();}
  function go(index) {pause();if(!state.execution)return;state.index=Math.max(0,Math.min(index,state.execution.events.length-1));render();}
  async function stopExecution() {
    if(!state.executionId || state.executionStatus!=='Running' || state.stopping)return;
    state.stopping=true;updatePlayButton();
    try {await api('stop',new URLSearchParams({executionId:state.executionId}));}
    catch(ex){state.stopping=false;error('error-banner',ex.message);}
    updatePlayButton();updateReportControls();
  }
  $('play').addEventListener('click',play);$('previous').addEventListener('click',()=>go(state.index-1));$('next').addEventListener('click',()=>go(state.index+1));$('reset').addEventListener('click',()=>go(0));
  $('stop-execution').addEventListener('click',stopExecution);
  $('timeline').addEventListener('input',()=>go(Number($('timeline').value)));
  $('speed').addEventListener('input',()=>{text('speed-value',`${$('speed').value}×`);document.documentElement.style.setProperty('--duration',`${Math.min(450,450/Number($('speed').value))}ms`);if(state.playing){clearTimeout(state.timer);schedule();}});
  document.addEventListener('keydown',e=>{if(document.querySelector('dialog[open]') || ['INPUT','TEXTAREA','SELECT','BUTTON'].includes(e.target.tagName) || e.ctrlKey || e.altKey || e.metaKey)return;if(e.code==='Space'){e.preventDefault();play();}if(e.key==='ArrowRight'){e.preventDefault();go(state.index+1);}if(e.key==='ArrowLeft'){e.preventDefault();go(state.index-1);}if(e.key==='Home'){e.preventDefault();go(0);}});
  function setView(view) {state.view=view;document.querySelectorAll('[data-view]').forEach(b=>{b.classList.toggle('active',b.dataset.view===view);b.setAttribute('aria-pressed',b.dataset.view===view?'true':'false');});for(const v of ['bars','array','tree'])$(`${v}-view`).hidden=v!==view;text('canvas-caption',view==='tree'?treeCaption():view==='array'?'ARRAY · VALUES AND INDICES':'ARRAY VISUALIZATION');render();}
  document.querySelectorAll('[data-view]').forEach(b=>b.addEventListener('click',()=>setView(b.dataset.view)));
  function snapshot() {return state.execution?.events[state.index] || {type:'ready',line:0,message:'Your dataset is ready. Press play to see the algorithm unfold.',array:state.dataset,active:[],settled:[],visited:[],low:0,high:state.dataset.length-1,node:-1,heapSize:state.dataset.length,metrics:{comparisons:0,swaps:0,writes:0,iterations:0,recursiveCalls:0}};}
  function classes(e,i) {
    let c='';if(e.visited[i])c+=' visited';if(e.active.includes(i))c+=' '+(e.type==='compare'?'compare':['swap','write'].includes(e.type)?e.type:'compare');if(e.settled[i])c+=' settled';
    if(state.algorithm==='binary' && !e.settled[i] && (i<e.low || i>e.high))c+=' excluded';return c;
  }
  function render() {
    const e=snapshot(),n=e.array.length;
    const unavailable=!state.execution || state.loading,eventCount=state.execution?.events.length||0;
    $('play').disabled=unavailable;$('reset').disabled=unavailable;$('previous').disabled=unavailable||state.index===0;$('next').disabled=unavailable||eventCount===0||state.index>=eventCount-1;$('timeline').disabled=unavailable;
    $('timeline').max=state.execution?Math.max(1,eventCount-1):1;$('timeline').value=state.index;
    text('step-counter',`${state.index} / ${state.execution?state.execution.events.length-1:0}`);text('step-explanation',e.message);text('operation-label',e.type==='ready'?'THE STARTING POINT':e.type==='complete'?'THE FINISHING TOUCH':e.type.toUpperCase()+' OPERATION');
    text('operation-icon',e.type==='complete'?'✓':['swap','write'].includes(e.type)?'⇄':e.type==='compare'?'≍':e.type==='call'?'⑂':'◎');
    for(const key of Object.keys(e.metrics))text('live-'+key,e.metrics[key].toLocaleString());
    [...$('pseudocode').children].forEach((li,i)=>li.classList.toggle('active',i===e.line-1));
    if(state.view==='bars')renderBars(e,n);if(state.view==='array')renderArray(e);if(state.view==='tree')renderTree(e);
    updatePlayButton();updateReportControls();
  }
  function renderBars(e,n) {
    const plot=$('bar-plot');plot.classList.toggle('dense',n>22);plot.classList.toggle('very-dense',n>42);
    if(state.barNodes.length!==n) {
      plot.replaceChildren();state.barNodes=[];
      for(let i=0;i<n;i++){const item=document.createElement('div');item.className='bar-item';item.innerHTML='<div class="bar"><span class="bar-value"></span></div><span class="bar-index"></span>';item.style.width=`${100/n}%`;state.barNodes.push(item);plot.append(item);}
      const zero=document.createElement('div');zero.className='zero-line';plot.append(zero);
    }
    const min=Math.min(0,...state.dataset),max=Math.max(0,...state.dataset),range=max-min||1,zero=-min/range*100;
    plot.querySelector('.zero-line').style.bottom=`${zero}%`;plot.querySelector('.zero-line').hidden=min>=0;
    const previous=state.lastBarStep;
    // Reassign actual bar nodes on swaps. CSS animates horizontal movement; writes animate height.
    if(state.execution && previous?.execution===state.execution && previous.index===state.index-1 && e.type==='swap') {
      const [a,b]=e.active;[state.barNodes[a],state.barNodes[b]]=[state.barNodes[b],state.barNodes[a]];
    } else if(state.execution && previous?.execution===state.execution && previous.index===state.index+1) {
      const undone=state.execution.events[previous.index];if(undone.type==='swap'){const[a,b]=undone.active;[state.barNodes[a],state.barNodes[b]]=[state.barNodes[b],state.barNodes[a]];}
    }
    state.barNodes.forEach((item,i)=>{
      item.style.left=`${i/n*100}%`;item.className='bar-item'+classes(e,i);item.title=`Index ${i}: ${e.array[i]}`;
      const bar=item.firstElementChild;bar.className='bar'+(e.array[i]<0?' negative':'');bar.style.height=`${Math.max(1,Math.abs(e.array[i])/range*86)}%`;
      // Reserve headroom while preserving a shared zero baseline for signed values.
      bar.style.bottom=`${e.array[i]<0 ? zero-(Math.abs(e.array[i])/range*86) : zero}%`;
      bar.firstElementChild.textContent=e.array[i];item.lastElementChild.textContent=i;
    });
    state.lastBarStep={execution:state.execution,index:state.index};
  }
  function renderArray(e) {
    $('array-view').replaceChildren(...e.array.map((v,i)=>{const cell=document.createElement('div');cell.className='array-cell'+classes(e,i);const value=document.createElement('strong');value.textContent=v;const index=document.createElement('small');index.textContent=i;cell.append(value,index);cell.title=`Index ${i}: ${v}`;return cell;}));
  }
  function svgElement(tag,attrs={},content) {const el=document.createElementNS('http://www.w3.org/2000/svg',tag);for(const [k,v]of Object.entries(attrs))el.setAttribute(k,v);if(content!==undefined)el.textContent=content;return el;}
  function renderTree(e) {
    const svg=$('tree-svg');if(!state.execution){svg.replaceChildren();return;}
    const heap=state.algorithm==='heap',binary=state.algorithm==='binary';
    let nodes=heap?e.array.map((v,i)=>({id:i,parent:i===0?-1:Math.floor((i-1)/2),depth:Math.floor(Math.log2(i+1))})):state.execution.tree||[];
    if(binary) {
      nodes=[];let previous=-1;
      state.execution.events.slice(0,state.index+1).forEach((event,step)=>{
        if(event.type==='select' && event.line===3) {
          const id=nodes.length,mid=event.active[0];
          nodes.push({id:`b${id}`,parent:previous,depth:id,startStep:step,endStep:Number.MAX_SAFE_INTEGER,low:event.low,high:event.high,mid,value:event.array[mid],branch:null});
          previous=`b${id}`;
        } else if(event.type==='range' && previous!==-1) {
          const last=nodes[nodes.length-1];
          nodes[nodes.length-1]={...last,branch:event.message.includes('left half')?'right':'left'};
        } else if(event.type==='found' && previous!==-1) {
          const last=nodes[nodes.length-1];
          nodes[nodes.length-1]={...last,found:true};
        }
      });
    } else if(!heap) {
      const observed=nodes.filter(x=>x.startStep<=state.index);
      const pending=[];
      for(const event of state.execution.events.slice(0,state.index+1)) {
        const parent=observed.find(x=>x.id===event.node);if(!parent)continue;
        let ranges=[];
        if(state.algorithm==='merge' && event.type==='split') {
          const mid=event.active[0];ranges=[[parent.low,mid],[mid+1,parent.high]];
        } else if(state.algorithm==='quick' && event.type==='partition' && event.line===7) {
          const pivot=event.active[0];ranges=[[parent.low,pivot-1],[pivot+1,parent.high]];
        }
        for(const [low,high] of ranges) {
          if(observed.some(x=>x.parent===parent.id&&x.low===low&&x.high===high)
             || pending.some(x=>x.parent===parent.id&&x.low===low&&x.high===high))continue;
          pending.push({id:`pending-${parent.id}-${low}-${high}`,parent:parent.id,low,high,depth:parent.depth+1,startStep:state.index+1,endStep:Number.MAX_SAFE_INTEGER,pending:true});
        }
      }
      nodes=[...observed,...pending];
    }
    const visible=heap?nodes:nodes.filter(x=>x.startStep<=state.index||x.pending);
    if(!visible.length){const message=binary?'Run a target search to reveal midpoint decisions.':'Press play to unfold the execution tree.';svg.replaceChildren(svgElement('text',{x:300,y:130,'text-anchor':'middle',fill:'var(--muted)',stroke:'none','font-size':14},message));svg.setAttribute('viewBox','0 0 600 260');svg.style.width='100%';svg.style.height='100%';state.treeKey='';return;}
    const key=state.algorithm+':'+visible.map(x=>x.id).join(',');
    if(key!==state.treeKey) {
      state.treeKey=key;svg.replaceChildren();const coords=new Map();let width=600,height=200;
      if(heap) {
        const depth=Math.floor(Math.log2(e.array.length));width=Math.max(600,Math.pow(2,depth)*60);height=(depth+1)*78+40;
        for(const nd of nodes){const first=Math.pow(2,nd.depth)-1,slots=Math.pow(2,nd.depth);coords.set(nd.id,{x:(nd.id-first+.5)/slots*width,y:nd.depth*78+35});}
      } else {
        const children=new Map();for(const nd of visible){if(!children.has(nd.parent))children.set(nd.parent,[]);children.get(nd.parent).push(nd);}
        for(const list of children.values())list.sort((a,b)=>(a.low||0)-(b.low||0));
        let leaf=0;function layout(nd){const kids=children.get(nd.id)||[];let x;if(!kids.length)x=65+leaf++*142;else{const xs=kids.map(layout);x=(xs[0]+xs[xs.length-1])/2;}coords.set(nd.id,{x,y:nd.depth*86+35});height=Math.max(height,nd.depth*86+90);return x;}
        for(const root of children.get(-1)||[])layout(root);width=Math.max(600,leaf*94+6);
        width=Math.max(width,leaf*142+40);
        if(leaf*142<600){const offset=(600-leaf*142)/2;for(const point of coords.values())point.x+=offset;}
      }
      svg.setAttribute('viewBox',`0 0 ${width} ${height}`);svg.style.width=`${width}px`;svg.style.height=`${height}px`;
      for(const nd of visible){const pos=coords.get(nd.id),parent=coords.get(nd.parent),owner=visible.find(x=>x.id===nd.parent);if(parent)svg.append(svgElement('path',{d:`M${parent.x} ${parent.y+17} C${parent.x} ${pos.y-22},${pos.x} ${pos.y-22},${pos.x} ${pos.y-17}`,class:'tree-edge'+(owner?.branch?` branch-${owner.branch}`:'')}));}
      for(const nd of visible){const pos=coords.get(nd.id),g=svgElement('g',{'data-node':nd.id,class:'tree-node'});g.append(svgElement(heap?'circle':'rect',heap?{cx:pos.x,cy:pos.y,r:20}:{x:pos.x-58,y:pos.y-19,width:116,height:38,rx:7}));g.append(svgElement('text',{x:pos.x,y:pos.y,'font-size':heap?12:10}));g.append(svgElement('text',{x:pos.x,y:pos.y+32,class:'node-caption'}));svg.append(g);}
      state.treeCoords=coords;
    }
    for(const nd of visible) {
      const group=svg.querySelector(`[data-node="${nd.id}"]`);if(!group)continue;
      const active=heap?e.active.includes(nd.id):binary?e.active.includes(nd.mid):nd.id===e.node;
      const done=heap?e.settled[nd.id]:binary?Boolean(nd.branch):nd.endStep<=state.index;
      const comparing=heap&&e.type==='compare'&&e.active.includes(nd.id);
      const pivot=state.algorithm==='quick'&&e.type==='partition'&&e.node===nd.id;
      const found=binary&&Boolean(nd.found);
      group.setAttribute('class','tree-node'+(active?' active':'')+(done?' done':'')+(nd.pending?' pending':'')+(comparing?' comparing':'')+(pivot?' pivot':'')+(found?' found':'')+(heap&&nd.id>=e.heapSize?' excluded':''));
      const label=heap?e.array[nd.id]:binary?`${nd.value}`:(()=>{
        let values=e.array;
        for(let i=state.index;i>=0;i--)if(state.execution.events[i]?.node===nd.id){values=state.execution.events[i].array;break;}
        const part=values.slice(nd.low,nd.high+1),shown=part.slice(0,5).join(',');
        return `[${shown}${part.length>5?',...':''}]`;
      })();
      group.querySelector('text').textContent=String(label);
      group.querySelector('.node-caption').textContent=heap?`index ${nd.id}`:binary?`${nd.branch?`go ${nd.branch}`:`target ${state.execution.target}`}`:`${nd.pending?'Pending · ':''}range ${nd.low}–${nd.high}`;
    }
    const focused=binary?nodes[nodes.length-1]?.id:heap?(e.active[0]??0):e.node,point=state.treeCoords?.get(focused),focusKey=state.algorithm+':'+focused;
    svg.querySelector('.tree-result')?.remove();
    if(binary&&(e.type==='missing'||(state.executionStatus==='Completed'&&state.execution.foundIndex<0)))svg.append(svgElement('text',{class:'tree-result',x:point?.x||300,y:(point?.y||80)+54,'text-anchor':'middle'},'Not Found'));
    if(point && state.treeFocus!==focusKey){const pane=$('tree-view');const first=!state.treeFocus;state.treeFocus=focusKey;let left=pane.scrollLeft,top=pane.scrollTop;if(first||point.x<left+45||point.x>left+pane.clientWidth-45)left=Math.max(0,point.x-pane.clientWidth/2);if(point.y<top+25)top=Math.max(0,point.y-25);else if(point.y>top+pane.clientHeight-45)top=Math.max(0,point.y-pane.clientHeight+45);pane.scrollTo({left,top,behavior:matchMedia('(prefers-reduced-motion: reduce)').matches?'instant':'smooth'});}
  }
  function updateAnalysis() {
    const ex=state.execution,a=ex.analysis;text('case-label',a.caseLabel);text('observed-complexity',a.observed);text('case-explanation',a.explanation);text('execution-time',`${ex.executionMicros.toFixed(2)} µs`);text('timing-note',a.timingNote);text('metric-note',a.metricNote);
    $('growth-legend').replaceChildren(...Object.entries(curveLabels).map(([key,label])=>{const b=document.createElement('button');b.textContent=label;b.style.setProperty('--curve',colors[key]);b.classList.toggle('off',state.hiddenCurves.has(key));b.setAttribute('aria-pressed',String(!state.hiddenCurves.has(key)));b.addEventListener('click',()=>{if(state.hiddenCurves.has(key))state.hiddenCurves.delete(key);else state.hiddenCurves.add(key);b.classList.toggle('off',state.hiddenCurves.has(key));b.setAttribute('aria-pressed',String(!state.hiddenCurves.has(key)));drawGrowth();});return b;}));drawGrowth();
  }
  function drawGrowth() {
    if(!state.execution)return;const svg=$('growth-chart'),log=$('growth-scale').value==='log';svg.replaceChildren();
    $('growth-legend').hidden=$('growth-scale').value==='operations';
    if($('growth-scale').value==='operations'){
      const metrics=Object.entries(state.execution.metrics),max=Math.max(1,...metrics.map(([,v])=>v));
      metrics.forEach(([key,value],i)=>{const px=54+i*94,height=value/max*125;const rect=svgElement('rect',{x:px,y:145-height,width:46,height:Math.max(1,height),rx:4,fill:Object.values(colors)[i],stroke:'none'});rect.append(svgElement('title',{},`${key}: ${value}`));svg.append(rect,svgElement('text',{x:px+23,y:137-height,'text-anchor':'middle'},value),svgElement('text',{x:px+23,y:166,'text-anchor':'middle'},key==='recursiveCalls'?'Calls':key[0].toUpperCase()+key.slice(1)));});
      text('chart-caption','Actual totals from this Java execution · hover a bar for its count');svg.onpointermove=null;svg.onpointerleave=null;return;
    }
    text('chart-caption','Reference functions · input size n · not measured runtime');
    const x=n=>40+(n-1)/79*460,y=v=>155-(log?Math.log10(v+1)/Math.log10(6401):v/6400)*140;
    for(const value of log?[0,10,100,1000,6400]:[0,1600,3200,4800,6400]){const py=y(value);svg.append(svgElement('line',{x1:40,y1:py,x2:500,y2:py,class:'gridline'}));svg.append(svgElement('text',{x:33,y:py+3,'text-anchor':'end'},value>=1000?(value/1000)+'k':value));}
    for(const n of [1,20,40,60,80])svg.append(svgElement('text',{x:x(n),y:174,'text-anchor':'middle'},n));
    for(const key of Object.keys(curveLabels)){if(state.hiddenCurves.has(key))continue;const d=state.execution.analysis.growth.map((p,i)=>`${i?'L':'M'}${x(p.n).toFixed(2)},${y(p[key]).toFixed(2)}`).join(' ');const path=svgElement('path',{d,stroke:colors[key],'stroke-width':2,fill:'none'});path.append(svgElement('title',{},`${curveLabels[key]} reference function`));svg.append(path);}
    const selected=state.dataset.length;svg.append(svgElement('line',{x1:x(selected),x2:x(selected),y1:12,y2:155,stroke:'var(--accent)','stroke-dasharray':'3 4','stroke-width':1}));
    const marker=svgElement('g',{'data-marker':'true'});svg.append(marker);
    svg.onpointermove=event=>{const box=svg.getBoundingClientRect(),n=Math.max(1,Math.min(80,Math.round(((event.clientX-box.left)/box.width*520-40)/460*79+1)));const p=state.execution.analysis.growth[n-1];marker.replaceChildren(svgElement('line',{x1:x(n),x2:x(n),y1:12,y2:155,stroke:'var(--muted)','stroke-dasharray':'2 3'}));text('chart-caption',`n = ${n} · n log₂ n = ${p.linearithmic.toFixed(1)} · n² = ${p.quadratic}`);};
    svg.onpointerleave=()=>{marker.replaceChildren();text('chart-caption','Reference functions · input size n · not measured runtime');};
  }
  $('growth-scale').addEventListener('change',drawGrowth);
  $('run-search').addEventListener('click',execute);$('target').addEventListener('change',execute);
  async function downloadReport(button,type) {
    if(!state.execution || state.loading || !state.executionId || !state.playbackStarted)return;
    button.disabled=true;button.setAttribute('aria-busy','true');error('error-banner','');
    try {
      const response=await fetch(`${base}/api/status-report`,{method:'POST',body:new URLSearchParams({executionId:state.executionId,type,step:String(state.index)}),headers:{'Content-Type':'application/x-www-form-urlencoded;charset=UTF-8'}});
      if(!response.ok) {
        let message='The PDF report could not be generated. Please retry.';
        try {const body=await response.json();if(body.error)message=body.error;}catch{}
        throw new Error(message);
      }
      if(!response.headers.get('Content-Type')?.toLowerCase().includes('application/pdf'))throw new Error('The server returned an invalid PDF report.');
      const url=URL.createObjectURL(await response.blob()),link=document.createElement('a');link.href=url;link.download=`algo-studio-${state.algorithm}-${type}.pdf`;link.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
      toast(type==='partial'?'Partial execution report downloaded.':type==='progress'?'Playback progress report downloaded.':type==='failure'?'Failure report downloaded.':'PDF execution report downloaded.');
    } catch(ex) {error('error-banner',ex.message || 'The PDF report could not be generated. Please retry.');}
    finally {button.removeAttribute('aria-busy');updateReportControls();}
  }
  $('report-button').addEventListener('click',()=>downloadReport($('report-button'),'completed'));
  $('partial-report-button').addEventListener('click',()=>downloadReport($('partial-report-button'),state.executionStatus==='Stopped'?'partial':'progress'));
  $('failure-report-button').addEventListener('click',()=>downloadReport($('failure-report-button'),'failure'));
  $('export').addEventListener('click',()=>{if(!state.execution)return;const blob=new Blob([JSON.stringify(state.execution,null,2)],{type:'application/json'});const url=URL.createObjectURL(blob),a=document.createElement('a');a.href=url;a.download=`algo-studio-${state.algorithm}-trace.json`;a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);toast('Complete Java execution trace exported.');});
  $('use-result').addEventListener('click',async()=>{if(!state.execution || definition().search)return;state.dataset=[...state.execution.output];state.source='sorted result';updateDatasetPreview();await execute();toast('Sorted output is now your input dataset.');});
  $('shuffle').addEventListener('click',async()=>{pause();$('shuffle').disabled=true;try{const data=await api('dataset',new URLSearchParams({mode:'random',size:state.dataset.length,min:5,max:90}));state.dataset=data.data;state.source='random input';updateDatasetPreview();await execute();}catch(ex){error('error-banner',ex.message);}finally{$('shuffle').disabled=false;}});
  function invalidatePreview(){state.inputRevision=(state.inputRevision||0)+1;state.prepared=null;$('dialog-preview').hidden=true;error('dataset-error','');}
  function setInput(mode){state.input=mode;invalidatePreview();document.querySelectorAll('[data-input]').forEach(b=>b.classList.toggle('active',b.dataset.input===mode));document.querySelectorAll('[data-input-panel]').forEach(p=>p.hidden=p.dataset.inputPanel!==mode);}
  document.querySelectorAll('[data-input]').forEach(b=>b.addEventListener('click',()=>setInput(b.dataset.input)));
  $('edit-dataset').addEventListener('click',()=>{pause();$('manual-data').value=state.dataset.join(', ');setInput('manual');$('dataset-dialog').showModal();});
  document.querySelectorAll('[data-close]').forEach(b=>b.addEventListener('click',()=>$(b.dataset.close).close()));
  for(const id of ['open-guide','guide-tip'])$(id).addEventListener('click',()=>{pause();$('guide-dialog').showModal();});
  document.querySelectorAll('dialog').forEach(dialog=>dialog.addEventListener('click',e=>{if(e.target===dialog){const r=dialog.getBoundingClientRect();if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)dialog.close();}}));
  $('dataset-form').addEventListener('input',invalidatePreview);
  $('excel-file').addEventListener('change',()=>{invalidatePreview();text('file-name',$('excel-file').files[0]?.name||'No file selected');});
  document.querySelectorAll('[data-preset]').forEach(b=>b.addEventListener('click',()=>{const presets={ordered:'5, 12, 18, 27, 31, 35, 42, 45, 53, 58, 64, 76',reversed:'76, 64, 58, 53, 45, 42, 35, 31, 27, 18, 12, 5',duplicates:'24, 12, 24, 48, 12, 36, 24, 48, 12, 36, 24, 12'};$('manual-data').value=presets[b.dataset.preset];invalidatePreview();}));
  function inputBody(){if(state.input==='excel'){const file=$('excel-file').files[0];if(!file)throw new Error('Choose an Excel workbook first.');if(file.size>3*1024*1024)throw new Error('Maximum Excel file size is 3 MB.');const body=new FormData();body.set('mode','excel');body.set('file',file);return body;}return new URLSearchParams(state.input==='manual'?{mode:'manual',data:$('manual-data').value}:{mode:'random',size:$('random-size').value,min:$('random-min').value,max:$('random-max').value});}
  async function prepareDataset(){if(state.prepared)return state.prepared;const revision=state.inputRevision;const data=await api('dataset',inputBody());if(revision!==state.inputRevision)throw new Error('The input changed during validation. Preview or apply your updated dataset again.');state.prepared=data;return data;}
  async function submitDataset(apply){$('preview-dataset').disabled=true;$('apply-dataset').disabled=true;error('dataset-error','');try{const data=await prepareDataset();text('dialog-preview-values',`${data.data.join(', ')}\n${data.size} values · ${data.sorted?'Ascending order':'Unsorted'}`);$('dialog-preview').hidden=false;if(apply){state.dataset=data.data;state.source=state.input==='excel'?'Excel import':state.input==='random'?'random input':'manual input';updateDatasetPreview();$('dataset-dialog').close();await execute();toast(`${data.size} values loaded.`);}}catch(ex){error('dataset-error',ex.message);}finally{$('preview-dataset').disabled=false;$('apply-dataset').disabled=false;}}
  $('preview-dataset').addEventListener('click',()=>submitDataset(false));$('dataset-form').addEventListener('submit',e=>{e.preventDefault();submitDataset(true);});
  async function init(){updateDatasetPreview();render();try{state.catalog=await api('algorithms');setupCatalog();updateDefinition();await execute();}catch(ex){error('error-banner','Unable to connect to the Java engine. '+ex.message);}}
  init();
})();
