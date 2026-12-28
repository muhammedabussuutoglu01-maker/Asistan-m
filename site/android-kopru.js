/* Yalnız Android uygulamasında yüklenir: WebView'de olmayan özellikler telefona yönlendirilir. */
(function () {
  if (!window.Telefon) return;
  /* Sessiz kalan hatalar ekranda görünsün */
  const goster = x => alert('Uygulama hatası: ' + x);
  addEventListener('error', e => { if (e.message) goster(e.message + ' (satır ' + e.lineno + ')'); });
  addEventListener('unhandledrejection', e => goster((e.reason && e.reason.message) || e.reason));
  const def = (o, k, v) => Object.defineProperty(o, k, { configurable: true, value: v });
  def(navigator, 'clipboard', { writeText: t => { Telefon.kopyala(String(t)); return Promise.resolve(); } });
  window.SpeechSynthesisUtterance = function (t) { this.text = t; };
  def(window, 'speechSynthesis', {
    get speaking() { return Telefon.konusuyor(); },
    speak: u => Telefon.oku(String(u.text)),
    cancel: () => Telefon.sus()
  });
  window.SpeechRecognition = function () {
    this.start = () => { window.__dinleyen = this; Telefon.dinle(); };
    this.stop = () => {};
  };
  window.__duyulan = t => {
    const r = window.__dinleyen; if (!r) return;
    if (t && r.onresult) r.onresult({ results: [[{ transcript: t }]] });
    if (r.onend) r.onend();
  };
  /* İndirmeler (yedek) */
  const tikla = HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click = function () {
    if (!this.download || !this.href.startsWith('blob:')) return tikla.call(this);
    const ad = this.download;
    fetch(this.href).then(r => r.blob()).then(b => {
      const f = new FileReader();
      f.onload = () => Telefon.kaydet(ad, b.type || 'application/json', f.result.split(',')[1] || '');
      f.readAsDataURL(b);
    });
  };
  /* PDF: pdfmake internetten geldikten sonra sarılır */
  document.addEventListener('DOMContentLoaded', () => {
    if (!window.pdfMake) return;
    const yap = pdfMake.createPdf.bind(pdfMake);
    pdfMake.createPdf = (...a) => {
      const p = yap(...a);
      p.download = ad => p.getBase64(d => Telefon.kaydet(ad, 'application/pdf', d));
      return p;
    };
  });
})();
