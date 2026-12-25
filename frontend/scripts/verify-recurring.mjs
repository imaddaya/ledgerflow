import { chromium, expect } from '@playwright/test';
import { mkdir } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
const origin=process.env.WEB_URL || 'http://127.0.0.1:3114';
const out=process.env.CAPTURE_DIR || fileURLToPath(new URL('../../docs/screenshots/recurring/',import.meta.url));await mkdir(out,{recursive:true});
const browser=await chromium.launch();const context=await browser.newContext({viewport:{width:1440,height:1000},timezoneId:'UTC',recordVideo:{dir:out,size:{width:1440,height:1000}}});const page=await context.newPage();
try{
 await page.goto(origin);await page.getByRole('button',{name:/Enter workspace/}).click();
 await page.getByRole('button',{name:'Recurring',exact:true}).click();
 await page.getByLabel(/^From account/).selectOption({index:1});await page.getByLabel(/^To account/).selectOption({index:2});
 const purpose='Simulated weekly supplier settlement '+String(Date.now()).slice(-6);
 await page.getByLabel('Amount USD',{exact:true}).fill('25.00');await page.getByLabel('Description',{exact:true}).fill(purpose);
 await page.getByLabel('Every (days)',{exact:true}).fill('7');
 await page.getByLabel('First run (your local time)',{exact:true}).fill(new Date(Date.now()+90000).toISOString().slice(0,16));
 await page.getByRole('button',{name:'Create simulated schedule'}).click();
 const row=page.getByRole('row').filter({hasText:purpose});await expect(row).toBeVisible();
 await page.screenshot({path:out+'/active-schedule.png',fullPage:true});
 await expect.poll(async()=>{await page.getByRole('button',{name:'Transfers',exact:false}).first().click();await page.getByLabel('Refresh data').click();return await page.getByText(purpose,{exact:true}).count();},{timeout:150000,intervals:[5000]}).toBeGreaterThan(0);
 await page.getByRole('button',{name:'Recurring',exact:true}).click();
 await row.getByRole('button',{name:'Pause',exact:true}).click();await expect(row).toContainText('paused');
 await row.getByRole('button',{name:'Resume',exact:true}).click();await expect(row).toContainText('active');
 await row.getByRole('button',{name:'Cancel schedule',exact:true}).click();await expect(row).toContainText('cancelled');
 await page.reload();await page.getByRole('button',{name:'Recurring',exact:true}).click();await expect(row).toContainText('cancelled');
 await page.screenshot({path:out+'/cancelled-schedule.png',fullPage:true});
 await page.setViewportSize({width:390,height:844});
 expect(await page.evaluate(()=>document.documentElement.scrollWidth<=window.innerWidth)).toBe(true);
 await page.screenshot({path:out+'/cancelled-schedule-mobile.png',fullPage:true});
 console.log('PASS: browser schedule creation, scheduler generated pending request, pause/resume/cancel and reload.');
}finally{await context.close();await browser.close();}
