import { h as head, a as attr, b as store_get, e as ensure_array_like, c as attr_class, d as attr_style, f as stringify, u as unsubscribe_stores, g as bind_props } from './index2-CgBlNkAX.js';
import { w as writable } from './utils-HlrlXctg.js';
import './state.svelte-O4oAUvAi.js';
import { e as escape_html } from './context-DxW9MBQS.js';

function html(value) {
  var html2 = String(value ?? "");
  var open = "<!---->";
  return open + html2 + "<!---->";
}
const colorScheme = writable("dark");
function _page($$renderer, $$props) {
  $$renderer.component(($$renderer2) => {
    var $$store_subs;
    let configuredCategoryOrder, visibleScoreboards, scoreboardsByCategory, categorySections, categoryOrder, pageTitle, versionInfo, versionLabel, versionTitle;
    let data = $$props["data"];
    let scoreboardOptions = {};
    let toasts = [];
    let expandedCategory = null;
    function sortScoreboards(a, b) {
      return (a.order || 999) - (b.order || 999);
    }
    function getCategoryIndex(category) {
      return configuredCategoryOrder.findIndex((section) => section.category === category);
    }
    function getOptionDefaults(scoreboard, fop = "") {
      const optionDefaults = {};
      scoreboard?.options?.forEach((opt) => {
        const platformValue = fop && opt.perPlatform && opt.platforms && Object.prototype.hasOwnProperty.call(opt.platforms, fop);
        optionDefaults[opt.key] = platformValue ? opt.platforms[fop] : opt.default;
      });
      return optionDefaults;
    }
    function getOptionContextKey(fop = "") {
      return fop ?? "";
    }
    function hasPlatformSettings(scoreboard) {
      return !isCompetitionWideScoreboard(scoreboard) && !scoreboard?.standalone && (scoreboard?.options || []).some((option) => option.perPlatform);
    }
    function optionsFor(type, fop = "") {
      const own = scoreboardOptions[type]?.[getOptionContextKey(fop)] || {};
      const scoreboard = data.scoreboards.find((candidate) => candidate.type === type);
      if (!fop || !hasPlatformSettings(scoreboard)) return own;
      const event = scoreboardOptions[type]?.[""] || {};
      const eventKeys = (scoreboard.options || []).filter((option) => !option.perPlatform).map((option) => option.key);
      return {
        ...own,
        ...Object.fromEntries(eventKeys.filter((key) => key in event).map((key) => [key, event[key]]))
      };
    }
    function isCompetitionWideScoreboard(scoreboard) {
      return scoreboard?.fopRequired === false;
    }
    function getSingleLauncherLabel(scoreboard) {
      return scoreboard?.standalone ? "Open" : "All Platforms";
    }
    function getOptionsButtonTitle(scoreboard, fop = "") {
      if (scoreboard?.standalone) {
        return "Configure options";
      }
      if (!fop || scoreboard?.fopRequired === false) {
        return scoreboard?.category === "documents" ? "Configure document options" : "Configure competition-wide options";
      }
      return scoreboard?.category === "documents" ? `Configure document options for Platform ${fop}` : `Configure options for Platform ${fop}`;
    }
    let defaultsInitialized = false;
    let confirmedFops = data.hasConfirmedFops ?? false;
    const defaultPageTitle = data.builtIn ? "OWLCMS Plug-ins" : "OWLCMS Tracker";
    function getScoreboardUrl(type, fop) {
      const options = optionsFor(type, fop);
      const params = new URLSearchParams();
      const scoreboard = data.scoreboards.find((s) => s.type === type);
      if (fop && scoreboard?.fopRequired !== false) {
        params.append("fop", fop);
      }
      Object.entries(options).forEach(([key, value]) => {
        const optionConfig = scoreboard?.options?.find((opt) => opt.key === key);
        if (optionConfig?.type === "password") return;
        const defaultValue = optionConfig?.default;
        if (value !== defaultValue && value !== void 0 && value !== null && (value !== "" || optionConfig?.type === "select")) {
          params.append(key, value);
        }
      });
      return `/${type}?${params.toString()}`;
    }
    data.languageNames || {};
    data.availableLocales || [];
    configuredCategoryOrder = Array.isArray(data.landingPageCategories) ? data.landingPageCategories : [];
    visibleScoreboards = data.scoreboards.filter((scoreboard) => scoreboard.order !== -1);
    scoreboardsByCategory = visibleScoreboards.reduce(
      (groups, scoreboard) => {
        const category = scoreboard?.category || "";
        if (!groups[category]) {
          groups[category] = [];
        }
        groups[category].push(scoreboard);
        return groups;
      },
      {}
    );
    categorySections = configuredCategoryOrder.map((section) => ({
      ...section,
      scoreboards: [...scoreboardsByCategory[section.category] || []].sort(sortScoreboards)
    })).filter((section) => section.scoreboards.length > 0);
    categoryOrder = (cat) => {
      const index = getCategoryIndex(cat);
      return index;
    };
    if (!defaultsInitialized && data.scoreboards?.length) {
      const initialOptions = {};
      data.scoreboards.forEach((scoreboard) => {
        initialOptions[scoreboard.type] = {};
        if (isCompetitionWideScoreboard(scoreboard) || scoreboard.standalone || hasPlatformSettings(scoreboard)) {
          initialOptions[scoreboard.type][""] = getOptionDefaults(scoreboard);
        }
        data.fops?.forEach((fop) => {
          initialOptions[scoreboard.type][fop] = getOptionDefaults(scoreboard, fop);
        });
      });
      scoreboardOptions = initialOptions;
      defaultsInitialized = true;
    }
    pageTitle = confirmedFops && data.competitionName && data.competitionName !== "OWLCMS Competition" ? data.competitionName : defaultPageTitle;
    versionInfo = data.versionInfo || {};
    versionLabel = versionInfo.trackerVersion ? `v${versionInfo.trackerVersion} · ${versionInfo.trackerCommit || "unknown"} · core ${versionInfo.trackerCoreVersion || "unknown"}` : "";
    versionTitle = versionInfo.trackerVersion ? `tracker ${versionInfo.trackerVersion} (${versionInfo.trackerCommit || "unknown"})
tracker-core ${versionInfo.trackerCoreVersion || "unknown"} (${versionInfo.trackerCoreCommit || "unknown"})
built ${versionInfo.builtAt || "unknown"}` : "";
    head($$renderer2, ($$renderer3) => {
      $$renderer3.title(($$renderer4) => {
        $$renderer4.push(`<title>${escape_html(pageTitle)}</title>`);
      });
    });
    $$renderer2.push(`<div class="lumo-app"${attr("data-color-scheme", store_get($$store_subs ??= {}, "$colorScheme", colorScheme))}><header class="lumo-navbar"><div class="lumo-navbar-inner"><div class="lumo-navbar-brand"><img src="/left.png" alt="OWLCMS" class="navbar-logo svelte-1uha8ag"/> <h1 class="lumo-navbar-title">${escape_html(pageTitle)}</h1></div> <div class="lumo-navbar-actions">`);
    {
      $$renderer2.push("<!--[!-->");
      if (confirmedFops) {
        $$renderer2.push("<!--[-->");
        $$renderer2.push(`<span class="lumo-badge lumo-badge-success">Connected · ${escape_html(data.fops.length)} ${escape_html(data.fops.length === 1 ? "platform" : "platforms")}</span>`);
      } else {
        $$renderer2.push("<!--[!-->");
        $$renderer2.push(`<span class="lumo-badge lumo-badge-warning">Waiting for OWLCMS</span>`);
      }
      $$renderer2.push(`<!--]-->`);
    }
    $$renderer2.push(`<!--]--> `);
    if (versionLabel) {
      $$renderer2.push("<!--[-->");
      $$renderer2.push(`<span class="lumo-text-secondary version-stamp svelte-1uha8ag"${attr("title", versionTitle)}>${escape_html(versionLabel)}</span>`);
    } else {
      $$renderer2.push("<!--[!-->");
    }
    $$renderer2.push(`<!--]--> <button type="button" class="lumo-btn lumo-btn-tertiary lumo-btn-icon"${attr("title", store_get($$store_subs ??= {}, "$colorScheme", colorScheme) === "dark" ? "Switch to light theme" : "Switch to dark theme")}${attr("aria-label", store_get($$store_subs ??= {}, "$colorScheme", colorScheme) === "dark" ? "Switch to light theme" : "Switch to dark theme")}>`);
    if (store_get($$store_subs ??= {}, "$colorScheme", colorScheme) === "dark") {
      $$renderer2.push("<!--[-->");
      $$renderer2.push(`<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="4"></circle><path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"></path></svg>`);
    } else {
      $$renderer2.push("<!--[!-->");
      $$renderer2.push(`<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"></path></svg>`);
    }
    $$renderer2.push(`<!--]--></button></div></div></header> <main class="lumo-main">`);
    {
      $$renderer2.push("<!--[!-->");
      if (!confirmedFops) {
        $$renderer2.push("<!--[-->");
        $$renderer2.push(`<div class="lumo-banner lumo-banner-warning" role="status"><div class="banner-body svelte-1uha8ag"><div class="lumo-banner-title">Waiting for competition data</div> <p class="banner-text svelte-1uha8ag">This page will automatically update when OWLCMS connects.</p></div></div>`);
      } else {
        $$renderer2.push("<!--[!-->");
      }
      $$renderer2.push(`<!--]-->`);
    }
    $$renderer2.push(`<!--]--> `);
    if (data.dropinProblems?.length > 0) {
      $$renderer2.push("<!--[-->");
      $$renderer2.push(`<div class="lumo-banner lumo-banner-error" role="alert"><div class="banner-body svelte-1uha8ag"><div class="lumo-banner-title">Plugins with errors</div> <!--[-->`);
      const each_array = ensure_array_like(data.dropinProblems);
      for (let $$index = 0, $$length = each_array.length; $$index < $$length; $$index++) {
        let problem = each_array[$$index];
        $$renderer2.push(`<p class="banner-text svelte-1uha8ag"><strong>${escape_html(problem.plugin)}</strong>: ${escape_html(problem.message)}`);
        if (problem.previousInUse) {
          $$renderer2.push("<!--[-->");
          $$renderer2.push(`. Using the previous version.`);
        } else {
          $$renderer2.push("<!--[!-->");
        }
        $$renderer2.push(`<!--]--></p>`);
      }
      $$renderer2.push(`<!--]--></div></div>`);
    } else {
      $$renderer2.push("<!--[!-->");
    }
    $$renderer2.push(`<!--]--> <div class="categories-stack svelte-1uha8ag"><!--[-->`);
    const each_array_1 = ensure_array_like(categorySections);
    for (let $$index_5 = 0, $$length = each_array_1.length; $$index_5 < $$length; $$index_5++) {
      let section = each_array_1[$$index_5];
      $$renderer2.push(`<section${attr_class("lumo-section svelte-1uha8ag", void 0, { "documents-section": section.category === "documents" })}${attr_style("", { order: categoryOrder(section.category) })}><button type="button" class="lumo-details-summary"${attr("aria-expanded", expandedCategory === section.category)}><svg class="lumo-details-chevron" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 4l4 4-4 4"></path></svg> <span class="category-heading svelte-1uha8ag">${escape_html(section.title)}</span> <span class="lumo-badge category-count svelte-1uha8ag">${escape_html(section.scoreboards.length)}</span></button> `);
      if (expandedCategory === section.category) {
        $$renderer2.push("<!--[-->");
        $$renderer2.push(`<div class="scoreboards-grid svelte-1uha8ag"><!--[-->`);
        const each_array_2 = ensure_array_like(section.scoreboards);
        for (let $$index_4 = 0, $$length2 = each_array_2.length; $$index_4 < $$length2; $$index_4++) {
          let scoreboard = each_array_2[$$index_4];
          if (section.category === "documents") {
            $$renderer2.push("<!--[-->");
            $$renderer2.push(`<article class="lumo-card scoreboard-card document-card svelte-1uha8ag"><h3 class="card-title svelte-1uha8ag">${escape_html(scoreboard.name)}</h3> <p class="card-description svelte-1uha8ag">${html(scoreboard.description)}</p> <div class="fop-links svelte-1uha8ag">`);
            if (confirmedFops) {
              $$renderer2.push("<!--[-->");
              if (scoreboard.fopRequired === false) {
                $$renderer2.push("<!--[-->");
                $$renderer2.push(`<div class="fop-list svelte-1uha8ag"><div class="fop-row svelte-1uha8ag"><a${attr("href", getScoreboardUrl(scoreboard.type, null))} class="lumo-btn lumo-btn-primary fop-link svelte-1uha8ag" target="_blank" rel="noopener noreferrer">Generate</a> `);
                if (scoreboard.additionalDependencies?.includes("puppeteer-core")) {
                  $$renderer2.push("<!--[-->");
                  $$renderer2.push(`<div class="pdf-btn-container svelte-1uha8ag"><a${attr("href", `/api/generate-pdf?type=${stringify(scoreboard.type)}`)} data-sveltekit-reload="" class="lumo-btn lumo-btn-error pdf-btn svelte-1uha8ag" title="Please be patient, PDF generation can take a minute"><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><polyline points="14 2 14 8 20 8"></polyline></svg> PDF</a></div>`);
                } else {
                  $$renderer2.push("<!--[!-->");
                }
                $$renderer2.push(`<!--]--> `);
                if (scoreboard.options && scoreboard.options.length > 0) {
                  $$renderer2.push("<!--[-->");
                  $$renderer2.push(`<button type="button" class="lumo-btn lumo-btn-secondary options-btn svelte-1uha8ag"${attr("title", getOptionsButtonTitle(scoreboard))}><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="3"></circle><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"></path></svg> Options</button>`);
                } else {
                  $$renderer2.push("<!--[!-->");
                }
                $$renderer2.push(`<!--]--></div></div>`);
              } else {
                $$renderer2.push("<!--[!-->");
                if (scoreboard.fopRequired === "optional") {
                  $$renderer2.push("<!--[-->");
                  $$renderer2.push(`<div class="fop-subheading svelte-1uha8ag">Document Views</div> <div class="fop-list svelte-1uha8ag"><!--[-->`);
                  const each_array_3 = ensure_array_like(data.fops);
                  for (let $$index_1 = 0, $$length3 = each_array_3.length; $$index_1 < $$length3; $$index_1++) {
                    let fop = each_array_3[$$index_1];
                    $$renderer2.push(`<div class="fop-row svelte-1uha8ag"><a${attr("href", getScoreboardUrl(scoreboard.type, fop))} class="lumo-btn lumo-btn-primary fop-link svelte-1uha8ag" target="_blank" rel="noopener noreferrer">Platform ${escape_html(fop)}</a> `);
                    if (scoreboard.options && scoreboard.options.length > 0) {
                      $$renderer2.push("<!--[-->");
                      $$renderer2.push(`<button type="button" class="lumo-btn lumo-btn-secondary options-btn svelte-1uha8ag"${attr("title", getOptionsButtonTitle(scoreboard, fop))}><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="3"></circle><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"></path></svg> Options</button>`);
                    } else {
                      $$renderer2.push("<!--[!-->");
                    }
                    $$renderer2.push(`<!--]--></div>`);
                  }
                  $$renderer2.push(`<!--]--> <div class="fop-row svelte-1uha8ag"><a${attr("href", getScoreboardUrl(scoreboard.type, null))} class="lumo-btn lumo-btn-secondary fop-link svelte-1uha8ag" target="_blank" rel="noopener noreferrer">All Platforms</a></div></div>`);
                } else {
                  $$renderer2.push("<!--[!-->");
                  $$renderer2.push(`<div class="fop-subheading svelte-1uha8ag">Document Views</div> <div class="fop-list svelte-1uha8ag"><!--[-->`);
                  const each_array_4 = ensure_array_like(data.fops);
                  for (let $$index_2 = 0, $$length3 = each_array_4.length; $$index_2 < $$length3; $$index_2++) {
                    let fop = each_array_4[$$index_2];
                    $$renderer2.push(`<div class="fop-row svelte-1uha8ag"><a${attr("href", getScoreboardUrl(scoreboard.type, fop))} class="lumo-btn lumo-btn-primary fop-link svelte-1uha8ag" target="_blank" rel="noopener noreferrer">Platform ${escape_html(fop)}</a> `);
                    if (scoreboard.options && scoreboard.options.length > 0) {
                      $$renderer2.push("<!--[-->");
                      $$renderer2.push(`<button type="button" class="lumo-btn lumo-btn-secondary options-btn svelte-1uha8ag"${attr("title", getOptionsButtonTitle(scoreboard, fop))}><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="3"></circle><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"></path></svg> Options</button>`);
                    } else {
                      $$renderer2.push("<!--[!-->");
                    }
                    $$renderer2.push(`<!--]--></div>`);
                  }
                  $$renderer2.push(`<!--]--></div>`);
                }
                $$renderer2.push(`<!--]-->`);
              }
              $$renderer2.push(`<!--]-->`);
            } else {
              $$renderer2.push("<!--[!-->");
              $$renderer2.push(`<div class="fop-list svelte-1uha8ag"><div class="fop-wait-pill svelte-1uha8ag">Awaiting OWLCMS connection…</div></div>`);
            }
            $$renderer2.push(`<!--]--></div></article>`);
          } else {
            $$renderer2.push("<!--[!-->");
            $$renderer2.push(`<article class="lumo-card scoreboard-card svelte-1uha8ag"><h3 class="card-title svelte-1uha8ag">${escape_html(scoreboard.name)}</h3> <p class="card-description svelte-1uha8ag">${html(scoreboard.description)}</p> <div class="fop-links svelte-1uha8ag">`);
            if (scoreboard.standalone || isCompetitionWideScoreboard(scoreboard)) {
              $$renderer2.push("<!--[-->");
              $$renderer2.push(`<div class="fop-list svelte-1uha8ag"><div class="fop-row svelte-1uha8ag"><a${attr("href", getScoreboardUrl(scoreboard.type, ""))} class="lumo-btn lumo-btn-primary fop-link svelte-1uha8ag" target="_blank" rel="noopener noreferrer">${escape_html(getSingleLauncherLabel(scoreboard))}</a> `);
              if (scoreboard.options && scoreboard.options.length > 0) {
                $$renderer2.push("<!--[-->");
                $$renderer2.push(`<button type="button" class="lumo-btn lumo-btn-secondary options-btn svelte-1uha8ag"${attr("title", getOptionsButtonTitle(scoreboard))}><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="3"></circle><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"></path></svg> Options</button>`);
              } else {
                $$renderer2.push("<!--[!-->");
              }
              $$renderer2.push(`<!--]--></div></div>`);
            } else {
              $$renderer2.push("<!--[!-->");
              if (confirmedFops) {
                $$renderer2.push("<!--[-->");
                if (hasPlatformSettings(scoreboard)) {
                  $$renderer2.push("<!--[-->");
                  $$renderer2.push(`<div class="fop-list event-settings svelte-1uha8ag"><div class="fop-row svelte-1uha8ag"><button type="button" class="lumo-btn lumo-btn-secondary event-settings-btn svelte-1uha8ag" title="Settings shared by all platforms">Event Settings</button></div></div>`);
                } else {
                  $$renderer2.push("<!--[!-->");
                }
                $$renderer2.push(`<!--]--> <div class="fop-subheading svelte-1uha8ag">Select Platform</div> <div class="fop-list svelte-1uha8ag"><!--[-->`);
                const each_array_5 = ensure_array_like(data.fops);
                for (let $$index_3 = 0, $$length3 = each_array_5.length; $$index_3 < $$length3; $$index_3++) {
                  let fop = each_array_5[$$index_3];
                  $$renderer2.push(`<div class="fop-row svelte-1uha8ag"><a${attr("href", getScoreboardUrl(scoreboard.type, fop))} class="lumo-btn lumo-btn-primary fop-link svelte-1uha8ag" target="_blank" rel="noopener noreferrer">Platform ${escape_html(fop)}</a> `);
                  if (scoreboard.options && scoreboard.options.length > 0) {
                    $$renderer2.push("<!--[-->");
                    $$renderer2.push(`<button type="button" class="lumo-btn lumo-btn-secondary options-btn svelte-1uha8ag"${attr("title", getOptionsButtonTitle(scoreboard, fop))}><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="3"></circle><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"></path></svg> Options</button>`);
                  } else {
                    $$renderer2.push("<!--[!-->");
                  }
                  $$renderer2.push(`<!--]--></div>`);
                }
                $$renderer2.push(`<!--]--></div>`);
              } else {
                $$renderer2.push("<!--[!-->");
                $$renderer2.push(`<div class="fop-list svelte-1uha8ag"><div class="fop-wait-pill svelte-1uha8ag">Awaiting OWLCMS connection…</div></div>`);
              }
              $$renderer2.push(`<!--]-->`);
            }
            $$renderer2.push(`<!--]--></div></article>`);
          }
          $$renderer2.push(`<!--]-->`);
        }
        $$renderer2.push(`<!--]--></div>`);
      } else {
        $$renderer2.push("<!--[!-->");
      }
      $$renderer2.push(`<!--]--></section>`);
    }
    $$renderer2.push(`<!--]--></div></main> `);
    {
      $$renderer2.push("<!--[!-->");
    }
    $$renderer2.push(`<!--]--> `);
    if (toasts.length > 0) {
      $$renderer2.push("<!--[-->");
      $$renderer2.push(`<div class="lumo-toast-container" aria-live="polite"><!--[-->`);
      const each_array_15 = ensure_array_like(toasts);
      for (let $$index_15 = 0, $$length = each_array_15.length; $$index_15 < $$length; $$index_15++) {
        let toast = each_array_15[$$index_15];
        $$renderer2.push(`<div${attr_class(`lumo-toast lumo-toast-${stringify(toast.variant)}`, "svelte-1uha8ag")} role="status"><span>${escape_html(toast.message)}</span> <button type="button" class="lumo-toast-close" aria-label="Dismiss notification">×</button></div>`);
      }
      $$renderer2.push(`<!--]--></div>`);
    } else {
      $$renderer2.push("<!--[!-->");
    }
    $$renderer2.push(`<!--]--></div>`);
    if ($$store_subs) unsubscribe_stores($$store_subs);
    bind_props($$props, { data });
  });
}

export { _page as default };
//# sourceMappingURL=_page.svelte-CRh3wQO-.js.map
