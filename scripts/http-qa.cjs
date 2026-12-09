const assert=require('node:assert/strict');
const fs=require('node:fs/promises');
const base='http://127.0.0.1:8080/algo-studio/api/';
(async()=>{
  const results=[];
  for(const extension of ['xls','xlsx']) {
    const data=new FormData();data.set('mode','excel');data.set('file',new Blob([await fs.readFile(`examples/dataset.${extension}`)]),`dataset.${extension}`);
    const response=await fetch(base+'dataset',{method:'POST',body:data});assert.equal(response.status,200);assert.deepEqual((await response.json()).data,[42,-5,18,0,64,18]);results.push(extension+' upload');
  }
  let body=new FormData();body.set('mode','excel');body.set('file',new Blob(['invalid workbook']),'invalid.xlsx');let response=await fetch(base+'dataset',{method:'POST',body});assert.equal(response.status,400);results.push('Malformed workbook: 400');
  body=new FormData();body.set('mode','excel');body.set('file',new Blob([Buffer.alloc(3*1024*1024+1)]),'oversized.xlsx');response=await fetch(base+'dataset',{method:'POST',body});assert.equal(response.status,413);results.push('Oversized workbook: 413');
  response=await fetch(base+'execute',{method:'POST',body:new URLSearchParams({algorithm:'binary',data:'3,1,2',target:'1'})});assert.equal(response.status,400);results.push('Unsorted Binary Search: 400');
  response=await fetch(base+'execute',{method:'POST',body:new URLSearchParams({algorithm:'selection',data:Array.from({length:80},(_,i)=>80-i).join(',')})});assert.equal(response.status,200);const trace=await response.json();assert.equal(trace.metrics.comparisons,3160);assert.equal(trace.events.at(-1).type,'complete');assert.equal(trace.output[0],1);assert.equal(trace.output[79],80);results.push('80-value full execution trace');
  response=await fetch(base+'execute',{method:'POST',body:new URLSearchParams({algorithm:'selection',data:'4,1,3',target:'0'})});assert.equal(response.status,200);const reportExecution=await response.json();assert.equal(reportExecution.metrics.comparisons,3);assert.equal(reportExecution.metrics.swaps,2);const cookie=response.headers.get('set-cookie')?.split(';',1)[0];assert.ok(cookie,'Execution must establish a report session');
  const report=await fetch(base+'report',{method:'POST',headers:{Cookie:cookie},body:new URLSearchParams({algorithm:'selection',data:'4,1,3',target:'0'})});assert.equal(report.status,200);assert.match(report.headers.get('content-type'),/application\/pdf/);assert.match(report.headers.get('content-disposition'),/algo-studio-selection-report\.pdf/);const pdf=Buffer.from(await report.arrayBuffer());assert.equal(pdf.subarray(0,5).toString('ascii'),'%PDF-');assert.ok(pdf.length>1000);results.push('PDF report download uses the completed execution session');
  const stale=await fetch(base+'report',{method:'POST',headers:{Cookie:cookie},body:new URLSearchParams({algorithm:'selection',data:'4,1,3,2',target:'0'})});assert.equal(stale.status,409);results.push('Stale PDF report request rejected');
  response=await fetch(base+'missing');assert.equal(response.status,404);results.push('Unknown endpoint: 404');
  await fs.writeFile('target/qa/http-report.json',JSON.stringify({passed:results.length,checks:results},null,2));console.log(results.map(v=>'PASS '+v).join('\n'));
})().catch(error=>{console.error(error);process.exitCode=1;});
