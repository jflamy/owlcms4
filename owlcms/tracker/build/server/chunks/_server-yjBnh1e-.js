import { existsSync } from 'fs';
import { platform } from 'os';

async function findChrome() {
  const plat = platform();
  const paths = {
    win32: [
      process.env.LOCALAPPDATA + "\\Google\\Chrome\\Application\\chrome.exe",
      process.env.PROGRAMFILES + "\\Google\\Chrome\\Application\\chrome.exe",
      process.env["PROGRAMFILES(X86)"] + "\\Google\\Chrome\\Application\\chrome.exe",
      process.env.LOCALAPPDATA + "\\Chromium\\Application\\chrome.exe"
    ],
    darwin: [
      "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
      "/Applications/Chromium.app/Contents/MacOS/Chromium"
    ],
    linux: [
      "/usr/bin/google-chrome",
      "/usr/bin/google-chrome-stable",
      "/usr/bin/chromium",
      "/usr/bin/chromium-browser",
      "/snap/bin/chromium"
    ]
  };
  const platformPaths = paths[plat] || paths.linux;
  for (const path of platformPaths) {
    if (path && existsSync(path)) {
      console.log(`[Chrome Finder] Found Chrome at: ${path}`);
      return path;
    }
  }
  console.warn("[Chrome Finder] Chrome not found in common locations");
  return null;
}
const PDF_TIMESTAMP_PATTERN = /\d{4}-\d{2}-\d{2} \d{2}h\d{2}$/;
function pad2(value) {
  return String(value).padStart(2, "0");
}
function formatPdfTimestamp(date = /* @__PURE__ */ new Date()) {
  const year = date.getFullYear();
  const month = pad2(date.getMonth() + 1);
  const day = pad2(date.getDate());
  const hours = pad2(date.getHours());
  const minutes = pad2(date.getMinutes());
  return `${year}-${month}-${day} ${hours}h${minutes}`;
}
function appendPdfTimestamp(filenameBase, timestamp = formatPdfTimestamp()) {
  const base = String(filenameBase).trim();
  if (!base) {
    return timestamp;
  }
  if (PDF_TIMESTAMP_PATTERN.test(base)) {
    return base;
  }
  return `${base} - ${timestamp}`;
}
function sanitizePdfFilename(filename) {
  return String(filename || "").replace(/[<>:"/\\|?*]/g, "-").replace(/\s+/g, " ").trim();
}
let puppeteer = null;
try {
  puppeteer = (await import('puppeteer-core')).default;
} catch {
}
async function GET({ url }) {
  if (!puppeteer) {
    return new Response(JSON.stringify({
      success: false,
      error: "PDF generation not available",
      message: "puppeteer-core is not installed.\n\nTo enable PDF generation:\n  npm install puppeteer-core\n\nYou also need Chrome or Chromium installed on the system.\n\nAlternative: Open the document in your browser and use Print → Save as PDF"
    }), {
      status: 503,
      headers: { "Content-Type": "application/json" }
    });
  }
  try {
    const type = url.searchParams.get("type") || "iwf-results";
    const params = new URLSearchParams();
    for (const [key, value] of url.searchParams.entries()) {
      if (key !== "type") {
        params.append(key, value);
      }
    }
    const port = process.env.PORT || 8096;
    const scoreboardUrl = `http://localhost:${port}/${type}?${params.toString()}`;
    console.log(`[PDF Generator] Rendering: ${scoreboardUrl}`);
    const executablePath = await findChrome();
    if (!executablePath) {
      return new Response(JSON.stringify({
        success: false,
        error: "Chrome not found",
        message: "Could not find Chrome/Chromium installation. Please ensure Chrome is installed."
      }), {
        status: 500,
        headers: { "Content-Type": "application/json" }
      });
    }
    console.log(`[PDF Generator] Using Chrome: ${executablePath}`);
    const browser = await puppeteer.launch({
      executablePath,
      headless: true,
      args: ["--no-sandbox", "--disable-setuid-sandbox"]
    });
    const page = await browser.newPage();
    await page.setViewport({ width: 1200, height: 800 });
    page.on("console", (msg) => {
      console.log(`[Browser Console] ${msg.type()}: ${msg.text()}`);
    });
    page.on("pageerror", (err) => {
      console.error(`[Browser Error] ${err.message}`);
    });
    console.log(`[PDF Generator] Loading page: ${scoreboardUrl}`);
    await page.goto(scoreboardUrl, {
      waitUntil: "domcontentloaded",
      timeout: 6e4
    });
    console.log("[PDF Generator] DOM loaded, waiting for content to render...");
    await new Promise((resolve) => setTimeout(resolve, 2e3));
    const usesPagedJs = await page.evaluate(() => {
      const scripts = document.querySelectorAll('script[src*="paged"]');
      const pagedElements = document.querySelector(".pagedjs_pages");
      return scripts.length > 0 || pagedElements !== null;
    });
    if (usesPagedJs) {
      console.log("[PDF Generator] Waiting for Paged.js to start (looking for .pagedjs_pages)...");
      await page.waitForSelector(".pagedjs_pages", { timeout: 18e4 });
      console.log("[PDF Generator] Paged.js started, waiting for page count to stabilize...");
      let lastPageCount = 0;
      let stableCount = 0;
      const requiredStableChecks = 4;
      while (stableCount < requiredStableChecks) {
        await new Promise((resolve) => setTimeout(resolve, 500));
        const currentPageCount = await page.evaluate(() => {
          return document.querySelectorAll(".pagedjs_page").length;
        });
        if (currentPageCount === lastPageCount && currentPageCount > 0) {
          stableCount++;
          console.log(`[PDF Generator] Page count stable at ${currentPageCount} (${stableCount}/${requiredStableChecks})`);
        } else {
          stableCount = 0;
          console.log(`[PDF Generator] Page count changed: ${lastPageCount} -> ${currentPageCount}`);
        }
        lastPageCount = currentPageCount;
      }
      console.log(`[PDF Generator] Page count stabilized at ${lastPageCount} pages`);
      const hasReadyFlag = await page.evaluate(() => window.__pagedjs_ready === true);
      if (!hasReadyFlag) {
        console.log("[PDF Generator] Waiting additional time for target-counter() computation...");
        await new Promise((resolve) => setTimeout(resolve, 1e3));
      }
      console.log("[PDF Generator] Paged.js rendering complete");
      const pageInfo = await page.evaluate(() => {
        const pages = document.querySelectorAll(".pagedjs_page");
        return Array.from(pages).map((p, i) => {
          const style = window.getComputedStyle(p);
          return {
            index: i + 1,
            width: style.width,
            height: style.height,
            classes: p.className
          };
        });
      });
      console.log(`[PDF Generator] Paged.js generated ${pageInfo.length} pages`);
      pageInfo.slice(0, 3).forEach((p) => {
        console.log(`  Page ${p.index}: ${p.width} x ${p.height}`);
      });
    } else {
      console.log("[PDF Generator] Simple document (no Paged.js), waiting for content...");
      await new Promise((resolve) => setTimeout(resolve, 1e3));
      console.log("[PDF Generator] Content ready");
    }
    const pageTitle = await page.title();
    console.log(`[PDF Generator] Page title: ${pageTitle}`);
    console.log("[PDF Generator] Page rendered, generating PDF...");
    const client = await page.createCDPSession();
    const { data } = await client.send("Page.printToPDF", {
      printBackground: true,
      preferCSSPageSize: true,
      displayHeaderFooter: false,
      generateDocumentOutline: true,
      // Enable PDF bookmarks
      scale: 1
    });
    const pdf = Buffer.from(data, "base64");
    await browser.close();
    console.log("[PDF Generator] PDF generated successfully");
    const filenameBase = appendPdfTimestamp(pageTitle || type);
    const sanitizedFilename = sanitizePdfFilename(`${filenameBase}.pdf`);
    return new Response(pdf, {
      headers: {
        "Content-Type": "application/pdf",
        "Content-Disposition": `attachment; filename="${sanitizedFilename}"`,
        "Cache-Control": "no-cache"
      }
    });
  } catch (error) {
    console.error("[PDF Generator] Error:", error);
    return new Response(JSON.stringify({
      success: false,
      error: error.message,
      stack: error.stack
    }), {
      status: 500,
      headers: { "Content-Type": "application/json" }
    });
  }
}

export { GET };
//# sourceMappingURL=_server-yjBnh1e-.js.map
