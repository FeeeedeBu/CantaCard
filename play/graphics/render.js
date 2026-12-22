// Genera icona e grafica in evidenza per Google Play: node play/graphics/render.js play/graphics
// (poi convertite con ImageMagick: icona RGBA, grafica senza trasparenza; vedi play/README.md).
const { chromium } = require('playwright');
const fs = require('fs');
const out = process.argv[2];
const card = `<g transform="rotate(-8 626 481.5)">
<path d="M395,285H897A60,60 0 0,1 957,345V678A60,60 0 0,1 897,738H395A60,60 0 0,1 335,678V345A60,60 0 0,1 395,285Z" fill="#000" fill-opacity=".2"/>
<path d="M375,255H877A60,60 0 0,1 937,315V648A60,60 0 0,1 877,708H375A60,60 0 0,1 315,648V315A60,60 0 0,1 375,255Z" fill="#fff" stroke="#0B4F4A" stroke-width="20" stroke-linejoin="round"/>
<path d="M325,338H927V405H325Z" fill="#0B4F4A"/>
<path d="M639,485A99,99 0 1,0 646,610A65,65 0 0,1 639,485Z" fill="#FF7A59"/>
<circle cx="557" cy="501" r="15" fill="#0B4F4A"/>
<path d="M673,497L741,462M685,543L757,538M675,592L742,622" fill="none" stroke="#0B4F4A" stroke-width="18" stroke-linecap="round"/>
</g>`;
// Icona del Play: la parte visibile (72 dp centrali) dell'icona adattiva da 108 dp.
const icon = `<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="18 18 72 72">
<rect width="108" height="108" fill="#0F766E"/><g transform="translate(0.79 13.07) scale(0.085)">${card}</g></svg>`;
// Grafica in evidenza: tessera a sinistra, a destra il nome, la descrizione breve e il motto.
const feature = (lines, motto) => `<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="500" viewBox="0 0 1024 500">
<rect width="1024" height="500" fill="#0F766E"/>
<g transform="translate(-85 -16) scale(0.52)">${card}</g>
<text x="466" y="178" font-family="Inter" font-weight="800" font-size="72" fill="#fff">CantaCard</text>
<text font-family="Inter" font-weight="600" font-size="31" fill="#DDF3F0">${lines.map((l,i)=>`<tspan x="469" y="${240+i*42}">${l}</tspan>`).join('')}</text>
<text x="469" y="${240+lines.length*42+22}" font-family="Inter" font-weight="800" font-size="33" fill="#FFB49E">${motto}</text>
</svg>`;
(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ deviceScaleFactor: 1 });
  const shots = [
    ['icon-512.svg', icon, 512, 512, true],
    ['feature-it.svg', feature(['Tessere fedeltà pronte in cassa,', 'anche senza rete.'], 'Con CantaCard, la carta canta!'), 1024, 500, false],
    ['feature-en.svg', feature(['Loyalty cards ready at the till,', 'even without a connection.'], 'Always at hand, always offline.'), 1024, 500, false],
  ];
  for (const [name, svg, w, h, alpha] of shots) {
    fs.writeFileSync(`${out}/${name}`, svg);
    await page.setViewportSize({ width: w, height: h });
    await page.setContent(`<html><body style="margin:0">${svg}</body></html>`);
    await page.screenshot({ path: `${out}/${name.replace('.svg', '.raw.png')}`, omitBackground: alpha });
  }
  await browser.close();
})();
