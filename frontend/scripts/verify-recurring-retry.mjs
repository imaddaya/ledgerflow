import { chromium, expect } from '@playwright/test';
const browser=await chromium.launch();const page=await browser.newPage({timezoneId:'Asia/Beirut'});
const origin=process.env.WEB_URL || 'http://127.0.0.1:3114';
const requests=[];let firstId='';
await page.route('**/api/recurring',async route=>{
 if(route.request().method()!=='POST')return route.continue();
 requests.push(route.request().postDataJSON());
 if(requests.length===1){const response=await route.fetch();expect(response.status()).toBe(201);firstId=(await response.json()).id;return route.abort('failed');}
 return route.continue();
});
try{
 await page.goto(origin);await page.getByRole('button',{name:/Enter workspace/}).click();await page.getByRole('button',{name:'Recurring',exact:true}).click();
 const defaultRun=await page.getByLabel('First run (your local time)',{exact:true}).inputValue();
 const delay=await page.evaluate(value=>new Date(value).getTime()-Date.now(),defaultRun);
 expect(delay).toBeGreaterThan(23.9*3600000);expect(delay).toBeLessThan(24.1*3600000);
 await page.getByLabel(/^From account/).selectOption({index:1});await page.getByLabel(/^To account/).selectOption({index:2});
 const purpose='Synthetic replay verification '+String(Date.now()).slice(-6);
 await page.getByLabel('Amount USD',{exact:true}).fill('12.50');await page.getByLabel('Description',{exact:true}).fill(purpose);await page.getByLabel('Every (days)',{exact:true}).fill('7');
 await page.getByLabel('First run (your local time)',{exact:true}).fill(new Date(Date.now()+86400000).toISOString().slice(0,16));
 await page.getByRole('button',{name:'Create simulated schedule'}).click();await expect(page.getByRole('alert')).toBeVisible();
 await page.getByRole('button',{name:'Create simulated schedule'}).click();await expect(page.getByRole('status').filter({hasText:'Simulated schedule created.'})).toContainText('Simulated schedule created.');
 expect(requests).toHaveLength(2);expect(requests[0].idempotencyKey).toBe(requests[1].idempotencyKey);
 const rows=await page.evaluate(async()=>await (await fetch('/api/recurring')).json());
 expect(rows.filter(row=>row.description===purpose).map(row=>row.id)).toEqual([firstId]);
 await page.getByRole('row').filter({hasText:purpose}).getByRole('button',{name:'Pause',exact:true}).click();
 await page.getByLabel('Amount USD',{exact:true}).fill('12.50');
 await page.getByLabel('Description',{exact:true}).fill(purpose+' corrected');
 await page.getByLabel('First run (your local time)',{exact:true}).fill('2020-01-01T12:00');
 await page.getByRole('button',{name:'Create simulated schedule'}).click();
 await expect(page.getByRole('alert')).toContainText('future first run');
 const correctedRun=await page.evaluate(()=>{const date=new Date(Date.now()+2*86400000);return new Date(date.getTime()-date.getTimezoneOffset()*60000).toISOString().slice(0,16);});
 await page.getByLabel('First run (your local time)',{exact:true}).fill(correctedRun);
 await page.getByRole('button',{name:'Create simulated schedule'}).click();
 await expect(page.getByRole('status').filter({hasText:'Simulated schedule created.'})).toContainText('Simulated schedule created.');
 expect(requests).toHaveLength(4);expect(requests[2].idempotencyKey).not.toBe(requests[3].idempotencyKey);
 await page.getByRole('row').filter({hasText:purpose+' corrected'}).getByRole('button',{name:'Cancel schedule',exact:true}).click();
 console.log('PASS: committed creation with a lost HTTP response replays one schedule with the same request key.');
 console.log('PASS: local-time defaults and edited failed request recovery.');
}finally{await browser.close();}

