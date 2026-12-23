// Turns guide.html (with badge.png and the screenshots beside it) into how-to-apply.pdf
const { chromium } = require('playwright');
const path = require('path');
(async () => {
  const b = await chromium.launch(); const p = await b.newPage();
  await p.goto('file://' + path.join(__dirname, 'guide.html')); await p.waitForTimeout(400);
  await p.pdf({ path: path.join(__dirname, 'how-to-apply.pdf'), format: 'A4', printBackground: true, preferCSSPageSize: true });
  await b.close();
})();
