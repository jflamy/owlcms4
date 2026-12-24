import"../../svelte/internal/disclose-version.js";import"../../svelte/internal/flags/legacy.js";import{onDestroy as I}from"../../svelte.js";import{b8 as m,b9 as M,aW as T,ba as _,a as c,b as D,p as W,g as e,ak as f,br as j,aV as z,C as V,d as n,a_ as h,bj as q}from"../../chunks/custom-element-Dub_y21y.js";import{i as A}from"../../chunks/if-BxSPDKi4.js";import{a as B,s as E}from"../../chunks/class-CvpMPzfk.js";import{i as F}from"../../chunks/lifecycle-DCuRNiOG.js";import{a as G,b as H}from"../../chunks/store-flD0OyHX.js";import{timer as J}from"../stores.js";import{isTimerInWarning as K}from"../timer-logic.js";import"../../chunks/index-DIeogL5L.js";import"../../chunks/snippet-Bhvrzxu4.js";import"../../chunks/index-DdKu5s3R.js";var L=T("<div><!></div>");const N={hash:"svelte-1he4d7p",code:`.timer.svelte-1he4d7p {font-size:4rem;font-weight:bold;text-align:center;color:#333;transition:color 0.3s ease;}.warning.svelte-1he4d7p {color:#ff9800;}.urgent.svelte-1he4d7p {color:#f44336;
    animation: svelte-1he4d7p-pulse 1s infinite;}
  
  @keyframes svelte-1he4d7p-pulse {
    0%, 100% { 
      opacity: 1;
      transform: scale(1);
    }
    50% { 
      opacity: 0.7;
      transform: scale(1.05);
    }
  }`};function re(d,b){W(b,!1),B(d,N);const s=()=>H(J,"$timer",w),[w,x]=G(),r=f(),u=f(),v=f();let a=f(0),o;function y(){i(),o=setInterval(()=>{const t=Date.now()-s().startTime;n(a,Math.max(0,s().duration-t)),e(a)<=0&&i()},100)}function i(){o&&(clearInterval(o),o=null),n(a,0)}I(()=>{i()}),m(()=>s(),()=>{s()?.state==="running"?y():s()?.state==="stopped"&&i()}),m(()=>e(a),()=>{n(r,Math.ceil(e(a)/1e3))}),m(()=>(s(),e(a)),()=>{n(u,K(s(),e(a)))}),m(()=>e(r),()=>{n(v,e(r)>0&&e(r)<=10)}),M(),F();var l=L();let g;var $=j(l);{var k=t=>{var p=h();_(()=>q(p,`${e(r)??""}s`)),c(t,p)},C=t=>{var p=h("--");c(t,p)};A($,t=>{s(),V(()=>s()?.state==="running")?t(k):t(C,!1)})}z(l),_(t=>g=E(l,1,"timer svelte-1he4d7p",null,g,t),[()=>({warning:e(u),urgent:e(v)})]),c(d,l),D(),x()}export{re as default};
