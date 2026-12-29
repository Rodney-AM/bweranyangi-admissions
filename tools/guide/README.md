# Parents' guide: how to apply online

`server/src/main/resources/static/site/guides/how-to-apply.pdf` (two pages, linked from the Admissions page and the
basic form) is made from the form's own screens:

1. Start the demo server (`start-website.bat`, or `PORT=8099 gradle :server:run`).
2. `cd tools/guide`, copy `server/src/main/resources/static/brand/badge.png` here, then `node screenshots.js`
   (pictures of each step, saved next to it).
3. `node render.js` makes `how-to-apply.pdf`; copy it to `server/src/main/resources/static/site/guides/`.

Change the words in `guide.html` when the form or the rules change (commitment fee, entry rules).
