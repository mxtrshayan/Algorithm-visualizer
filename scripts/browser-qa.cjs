// Optional test tooling only. The application itself has no Node dependency.
const { chromium } = require('../.tools/browser-qa/node_modules/playwright');
const assert = require('node:assert/strict');
const fs = require('node:fs/promises');
const path = require('node:path');
const root = path.resolve(__dirname, '..');
const out = path.join(root, 'target', 'qa');
const url = 'http://127.0.0.1:8080/algo-studio/';
(async()=>{
  await fs.mkdir(out,{recursive:true});
  const browser=await chromium.launch({executablePath:process.env.CHROME_PATH||'C:/Program Files/Google/Chrome/Application/chrome.exe',headless:true});
  const page=await browser.newPage({viewport:{width:1440,height:1080},deviceScaleFactor:1});
  const errors=[],checks=[];page.on('pageerror',e=>errors.push(e.message));
  const check=(name)=>{checks.push(name);console.log('PASS '+name);};
  const ready=()=>page.waitForFunction(()=>!document.body.classList.contains('loading')&&['completed','stopped','failed'].includes(document.getElementById('execution-status').dataset.status));
  const readTrace=id=>page.evaluate(async executionId=>{
    let events=[],result;
    do {
      const response=await fetch(`${document.body.dataset.base}/api/poll?executionId=${encodeURIComponent(executionId)}&from=${events.length}`,{cache:'no-store'});
      result=await response.json();if(!response.ok)throw new Error(result.error||'Trace polling failed.');
      events.push(...result.events);if(result.status==='Running')await new Promise(resolve=>setTimeout(resolve,20));
    } while(result.status==='Running');
    return {...result,events};
  },id);
  const search=async target=>{
    await page.locator('#target').evaluate((input,value)=>{input.value=value;},String(target));
    const started=page.waitForResponse(r=>r.url().endsWith('/api/start')&&r.request().method()==='POST');
    await page.locator('#run-search').evaluate(button=>button.click());
    return (await started).json();
  };
  const timeline=async value=>{await page.locator('#timeline').fill(String(value));await page.locator('#timeline').dispatchEvent('input');};
  const load=async data=>{await page.locator('#edit-dataset').click();await page.locator('#manual-data').fill(data);await page.locator('#apply-dataset').click();await page.locator('#dataset-dialog').waitFor({state:'hidden'});await ready();};
  const algorithm=async id=>{await page.locator(`[data-algorithm="${id}"]`).click();await ready();};
  try {
    const first=page.waitForResponse(r=>r.url().endsWith('/api/start')&&r.request().method()==='POST');
    const response=await page.goto(url,{waitUntil:'networkidle'});assert.equal(response.status(),200);const started=await(await first).json();const execution=await readTrace(started.executionId);await ready();
    assert.equal(await page.locator('.bar-item').count(),12);assert.equal(await page.locator('[data-algorithm]').count(),8);assert.equal(await page.locator('#algorithm-name').textContent(),'Bubble Sort');
    assert.equal(await page.locator('#report-button').isHidden(),true);assert.equal(await page.locator('#partial-report-button').isHidden(),true);assert.match(await page.locator('#execution-status').textContent(),/Play to report/);
    await page.screenshot({path:path.join(out,'desktop-light.png'),fullPage:true,animations:'disabled'});check('JSP, catalog, Java execution, and initial bar rendering');
    await page.locator('#play').click();assert.equal(await page.locator('#partial-report-button').isVisible(),true);const initialProgressDownload=page.waitForEvent('download');await page.locator('#partial-report-button').click();const initialProgressPdf=await initialProgressDownload;assert.match(initialProgressPdf.suggestedFilename(),/bubble-progress\.pdf/);await initialProgressPdf.saveAs(path.join(out,'initial-progress-report.pdf'));await page.waitForFunction(()=>Number(document.getElementById('timeline').value)>0);await page.locator('#play').click();assert.equal(await page.locator('#partial-report-button').isVisible(),true);assert.equal(await page.locator('#report-button').isHidden(),true);
    const progressDownload=page.waitForEvent('download');await page.locator('#partial-report-button').click();const progressPdf=await progressDownload;assert.match(progressPdf.suggestedFilename(),/bubble-progress\.pdf/);await progressPdf.saveAs(path.join(out,'progress-report.pdf'));check('No report before playback; progress PDF reflects the displayed step');
    await timeline(execution.events.length-1);assert.equal(await page.locator('#report-button').isVisible(),true);
    const completedDownload=page.waitForEvent('download');await page.locator('#report-button').click();const completedPdf=await completedDownload;assert.match(completedPdf.suggestedFilename(),/bubble-completed\.pdf/);await completedPdf.saveAs(path.join(out,'completed-report.pdf'));check('Final playback step enables and downloads the completed PDF report');
    await timeline(0);
    if(process.argv.includes('--preview')) {console.log(JSON.stringify({errors,checks}));return;}
    await page.locator('#next').click();assert.match(await page.locator('#step-counter').textContent(),/^1 \/ /);assert.equal(await page.locator('#pseudocode li.active').count(),1);
    await page.locator('#previous').click();assert.match(await page.locator('#step-counter').textContent(),/^0 \/ /);check('Next/previous restore state and pseudocode');
    const swap=execution.events.findIndex(e=>e.type==='swap');await timeline(swap-1);await page.locator('#next').click();assert.equal(await page.locator('#live-swaps').textContent(),'1');assert.equal(await page.locator('.bar-item.swap').count(),2);
    await page.locator('#previous').click();assert.equal(await page.locator('#live-swaps').textContent(),'0');check('Actual swap event and reverse counters');
    await page.locator('#play').click();await page.waitForFunction(()=>Number(document.getElementById('timeline').value)>5);await page.locator('#play').click();const paused=await page.locator('#timeline').inputValue();await page.waitForTimeout(750);assert.equal(await page.locator('#timeline').inputValue(),paused);assert.equal(await page.locator('#play').getAttribute('aria-label'),'Resume');await page.locator('#reset').click();check('Play, pause, resume label, and reset');
    await page.locator('[data-view="array"]').click();await timeline(execution.events.length-1);assert.match(await page.locator('#step-explanation').textContent(),/Sorting complete/);assert.equal(await page.locator('.array-cell.settled').count(),12);check('Complete array and sorted-element highlighting');
    await page.locator('#edit-dataset').click();await page.locator('#manual-data').fill('3, bad, 1');await page.locator('#apply-dataset').click();await page.locator('#dataset-error:not([hidden])').waitFor();assert.match(await page.locator('#dataset-error').textContent(),/whole numbers/);await page.locator('#manual-data').fill('-5, 0, 12, -5, 3');await page.locator('#preview-dataset').click();await page.locator('#dialog-preview:not([hidden])').waitFor();assert.match(await page.locator('#dialog-preview-values').textContent(),/5 values/);await page.locator('#apply-dataset').click();await page.locator('#dataset-dialog').waitFor({state:'hidden'});await ready();check('Manual validation, negative values, duplicates, and dataset preview');
    const mergeStart=page.waitForResponse(r=>r.url().endsWith('/api/start')&&r.request().method()==='POST');await page.locator('[data-algorithm="merge"]').click();const mergeRun=await(await mergeStart).json();const mergeTrace=await readTrace(mergeRun.executionId);await ready();await page.locator('[data-view="tree"]').click();const splitStep=mergeTrace.events.findIndex(e=>e.type==='split');await timeline(splitStep);assert.ok(await page.locator('.tree-node.pending').count()>0);assert.equal(await page.locator('.tree-node text').first().textContent(),'[-5,0,12,-5,3]');assert.ok(await page.locator('.tree-edge').count()>0);await page.screenshot({path:path.join(out,'merge-tree.png'),fullPage:false,animations:'disabled'});check('Merge tree shows actual root subarray, pending splits, and edges');
    const quickStart=page.waitForResponse(r=>r.url().endsWith('/api/start')&&r.request().method()==='POST');await page.locator('[data-algorithm="quick"]').click();const quickRun=await(await quickStart).json();const quickTrace=await readTrace(quickRun.executionId);await ready();const pivotStep=quickTrace.events.findIndex(e=>e.type==='partition'&&e.line===3);await timeline(pivotStep);assert.ok(await page.locator('.tree-node.pivot').count()>0);await timeline(Number(await page.locator('#timeline').getAttribute('max')));assert.ok(await page.locator('.tree-node.done').count()>0);check('Quick Sort highlights actual pivot and completed partitions');
    await algorithm('heap');assert.equal(await page.locator('.tree-node').count(),5);await timeline(12);assert.ok(await page.locator('.tree-edge').count()>0);check('Live Heap Sort tree');
    await algorithm('selection');await algorithm('insertion');await page.locator('#use-result').click();await ready();assert.match(await page.locator('#dataset-meta').textContent(),/sorted result/);check('Selection, Insertion, and use-sorted-result flow');
    await algorithm('binary');await search('0');await ready();assert.equal(await page.locator('#case-label').textContent(),'Best case');await page.locator('[data-view="tree"]').click();await timeline(Number(await page.locator('#timeline').getAttribute('max')));assert.match(await page.locator('#step-explanation').textContent(),/index 2/);assert.ok(await page.locator('.tree-node.found').count()>0);check('Binary Search midpoint decision-tree visualization');
    const branchRun=await search('12');const branchTrace=await readTrace(branchRun.executionId);await ready();const rightBranch=branchTrace.events.findIndex(e=>e.type==='range'&&e.message.includes('left half'));const branchChild=branchTrace.events.findIndex((e,i)=>i>rightBranch&&e.type==='select'&&e.line===3);await timeline(branchChild);assert.ok(await page.locator('.tree-edge.branch-right').count()>0);check('Binary Search highlights the target-directed branch');
    const missRun=await search('99');const missTrace=await readTrace(missRun.executionId);await ready();await page.locator('[data-view="tree"]').click();await timeline(missTrace.events.findIndex(e=>e.type==='missing'));assert.equal(await page.locator('.tree-result').textContent(),'Not Found');check('Binary Search decision tree marks a missing target');
    await page.locator('#edit-dataset').click();await page.locator('#manual-data').fill('3,1,2');await page.locator('#apply-dataset').click();await page.locator('#error-banner:not([hidden])').waitFor();assert.match(await page.locator('#error-banner').textContent(),/ascending input/);assert.equal(await page.locator('#play').isEnabled(),false);check('Unsorted Binary Search rejection');
    await algorithm('linear');await page.locator('#target').fill('3');await page.locator('#run-search').click();await ready();assert.equal(await page.locator('#case-label').textContent(),'Best case');await page.locator('#target').fill('99');await page.locator('#run-search').click();await ready();await timeline(Number(await page.locator('#timeline').getAttribute('max')));assert.match(await page.locator('#step-explanation').textContent(),/not found/);check('Linear Search best-case and missing target');
    await page.locator('#edit-dataset').click();await page.locator('[data-input="random"]').click();await page.locator('#random-size').fill('8');await page.locator('#random-min').fill('-2');await page.locator('#random-max').fill('2');await page.locator('#preview-dataset').click();await page.locator('#dialog-preview:not([hidden])').waitFor();await page.locator('#apply-dataset').click();await page.locator('#dataset-dialog').waitFor({state:'hidden'});await ready();assert.match(await page.locator('#dataset-meta').textContent(),/8 values/);check('Java random input and preserved preview');
    for(const extension of ['xls','xlsx']) {
      const fixture=path.join(root,'target','fixtures','sample.'+extension);
      await page.locator('#edit-dataset').click();await page.locator('[data-input="excel"]').click();await page.locator('#excel-file').setInputFiles(fixture);await page.locator('#apply-dataset').click();await page.locator('#dataset-dialog').waitFor({state:'hidden'});await ready();assert.match(await page.locator('#dataset-meta').textContent(),/6 values · Excel/);check(extension+' multipart Excel upload through the UI');
    }
    await algorithm('bubble');
    await page.locator('#edit-dataset').click();await page.locator('#manual-data').fill(Array.from({length:80},(_,i)=>80-i).join(','));await page.locator('#apply-dataset').click();await page.locator('#dataset-dialog').waitFor({state:'hidden'});await page.locator('#stop-execution:not([hidden])').waitFor();await page.locator('#stop-execution').click();await page.waitForFunction(()=>document.getElementById('execution-status').textContent==='Stopped');assert.equal(await page.locator('#report-button').isHidden(),true);assert.equal(await page.locator('#partial-report-button').isHidden(),true);await page.locator('#play').click();await page.waitForFunction(()=>Number(document.getElementById('timeline').value)>0);await page.locator('#play').click();assert.equal(await page.locator('#partial-report-button').isVisible(),true);const partialDownload=page.waitForEvent('download');await page.locator('#partial-report-button').click();const partialPdf=await partialDownload;assert.match(partialPdf.suggestedFilename(),/bubble-partial\.pdf/);await partialPdf.saveAs(path.join(out,'partial-report.pdf'));check('Stopped run requires playback and offers only a partial PDF');
    await load('42,18,64,31,53,12,76,27,45,68,35,58');await page.locator('[data-view="bars"]').click();
    const downloadPromise=page.waitForEvent('download');await page.locator('#export').click();const download=await downloadPromise;await download.saveAs(path.join(out,'export.json'));const exported=JSON.parse(await fs.readFile(path.join(out,'export.json'),'utf8'));assert.equal(exported.events.at(-1).type,'complete');check('Full JSON execution export');
    await page.locator('#growth-scale').selectOption('linear');await page.locator('#growth-legend button').filter({hasText:'O(n²)'}).click();assert.equal(await page.locator('#growth-legend button.off').count(),1);check('Growth chart scale and series toggle');
    await page.locator('#growth-scale').selectOption('operations');assert.equal(await page.locator('#growth-chart rect').count(),5);assert.match(await page.locator('#chart-caption').textContent(),/Actual totals/);await page.locator('#growth-scale').selectOption('log');check('Actual performance statistics chart');
    await page.locator('#theme-toggle').click();assert.equal(await page.locator('html').getAttribute('data-theme'),'dark');await page.screenshot({path:path.join(out,'desktop-dark.png'),fullPage:true,animations:'disabled'});await page.reload();await ready();assert.equal(await page.locator('html').getAttribute('data-theme'),'dark');await page.locator('#theme-toggle').click();check('Dark theme and persistence');
    for(const width of [390,768,1280]){await page.setViewportSize({width,height:900});await page.waitForTimeout(200);assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),`No horizontal page overflow at ${width}px`);await page.screenshot({path:path.join(out,`responsive-${width}.png`),fullPage:true,animations:'disabled'});}
    check('390px mobile, 768px tablet, and 1280px desktop layouts');
    await page.setViewportSize({width:1440,height:1080});await page.locator('#open-guide').click();assert.ok(await page.locator('#guide-dialog').isVisible());await page.locator('[data-close="guide-dialog"]').click();check('Field guide dialog');
    assert.deepEqual(errors,[]);check('No uncaught browser errors');
    await fs.writeFile(path.join(out,'report.json'),JSON.stringify({checks,errors,passed:checks.length},null,2));console.log(`${checks.length} browser checks passed.`);
  } finally {await browser.close();}
})().catch(error=>{console.error(error);process.exitCode=1;});


