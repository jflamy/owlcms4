function e(n,...r){return String(n).replace(/\{(\d+)\}/g,(i,t)=>t in r?String(r[t]):i)}export{e as f};
