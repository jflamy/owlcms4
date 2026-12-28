const manifest = (() => {
function __memo(fn) {
	let value;
	return () => value ??= (value = fn());
}

return {
	appDir: "_app",
	appPath: "_app",
	assets: new Set(["combined-displays.html","favicon.svg","left.png","paged.polyfill.js","plugin-runtime/app/environment.js","plugin-runtime/app/stores.js","plugin-runtime/chunks/actions-Cr20BbpP.js","plugin-runtime/chunks/attributes-CL_4dNPj.js","plugin-runtime/chunks/class-CdpDSI0k.js","plugin-runtime/chunks/custom-element-CnXa9VhQ.js","plugin-runtime/chunks/each-CZg0q-gs.js","plugin-runtime/chunks/html-zzO7k8aK.js","plugin-runtime/chunks/if-ClkaWfdI.js","plugin-runtime/chunks/index-CfaUddq2.js","plugin-runtime/chunks/index-DIeogL5L.js","plugin-runtime/chunks/input-CCdm5fUA.js","plugin-runtime/chunks/lifecycle-BrZ1YBph.js","plugin-runtime/chunks/loop-BGGTUj09.js","plugin-runtime/chunks/media-query-ComrwkJ4.js","plugin-runtime/chunks/props-B3kTn9P-.js","plugin-runtime/chunks/props-abfLb0nn.js","plugin-runtime/chunks/slot-DvdMP0en.js","plugin-runtime/chunks/snippet-p9plF7vd.js","plugin-runtime/chunks/store-COnraGGh.js","plugin-runtime/chunks/style-DDaEKYTY.js","plugin-runtime/chunks/svelte-component-DmUd7u5P.js","plugin-runtime/host.js","plugin-runtime/lib/celebrations-scoreboard-url.js","plugin-runtime/lib/celebrations-video-urls.js","plugin-runtime/lib/components/AthletesGrid.svelte.js","plugin-runtime/lib/components/CountdownTimer.svelte.js","plugin-runtime/lib/components/CurrentAttemptBar.svelte.js","plugin-runtime/lib/components/DecisionBlockBar.svelte.js","plugin-runtime/lib/components/OrderedList.svelte.js","plugin-runtime/lib/components/PlatesElement.svelte.js","plugin-runtime/lib/components/PlatesGallery.svelte.js","plugin-runtime/lib/components/RecordsSection.svelte.js","plugin-runtime/lib/components/ScoreboardTimer.svelte.js","plugin-runtime/lib/components/StandardScoreboard.svelte.js","plugin-runtime/lib/components/Timer.svelte.js","plugin-runtime/lib/components/UploadList.svelte.js","plugin-runtime/lib/components/VoteLights.svelte.js","plugin-runtime/lib/decision-block-display.js","plugin-runtime/lib/decision-display.js","plugin-runtime/lib/home-page-data.js","plugin-runtime/lib/home-texts.js","plugin-runtime/lib/jury-review-display.js","plugin-runtime/lib/message-texts.js","plugin-runtime/lib/option-texts.js","plugin-runtime/lib/option-visibility.js","plugin-runtime/lib/ordered-list.js","plugin-runtime/lib/page-texts.js","plugin-runtime/lib/pdf-filenames.js","plugin-runtime/lib/plugin-instances.js","plugin-runtime/lib/plugin-upload.js","plugin-runtime/lib/sinclair-coefficients.js","plugin-runtime/lib/sse-client.js","plugin-runtime/lib/stores.js","plugin-runtime/lib/theme.js","plugin-runtime/lib/timer-logic.js","plugin-runtime/lib/url-language.js","plugin-runtime/svelte/animate.js","plugin-runtime/svelte/easing.js","plugin-runtime/svelte/internal/client.js","plugin-runtime/svelte/internal/disclose-version.js","plugin-runtime/svelte/internal/flags/legacy.js","plugin-runtime/svelte/motion.js","plugin-runtime/svelte/reactivity.js","plugin-runtime/svelte/store.js","plugin-runtime/svelte/transition.js","plugin-runtime/svelte.js"]),
	mimeTypes: {".html":"text/html",".svg":"image/svg+xml",".png":"image/png",".js":"text/javascript",".xlsx":""},
	_: {
		client: {start:"_app/immutable/entry/start.GZv5UWBg.js",app:"_app/immutable/entry/app.DCywvHyn.js",imports:["_app/immutable/entry/start.GZv5UWBg.js","_app/immutable/chunks/D3lgJvh2.js","_app/immutable/chunks/j6bTpuDp.js","_app/immutable/chunks/CxtfOWf-.js","_app/immutable/entry/app.DCywvHyn.js","_app/immutable/chunks/CZC93b8e.js","_app/immutable/chunks/CxtfOWf-.js","_app/immutable/chunks/j6bTpuDp.js","_app/immutable/chunks/CWj6FrbW.js","_app/immutable/chunks/Df-ELpSR.js"],stylesheets:[],fonts:[],uses_env_dynamic_public:false},
		nodes: [
			__memo(() => import('./chunks/0-BMtpDpZo.js')),
			__memo(() => import('./chunks/1-C3nyWAyC.js')),
			__memo(() => import('./chunks/2-DgC880zo.js')),
			__memo(() => import('./chunks/3-dXy5Q6GI.js'))
		],
		remotes: {
			
		},
		routes: [
			{
				id: "/",
				pattern: /^\/$/,
				params: [],
				page: { layouts: [0,], errors: [1,], leaf: 2 },
				endpoint: null
			},
			{
				id: "/api/celebrations-media/[source]/[clip]",
				pattern: /^\/api\/celebrations-media\/([^/]+?)\/([^/]+?)\/?$/,
				params: [{"name":"source","optional":false,"rest":false,"chained":false},{"name":"clip","optional":false,"rest":false,"chained":false}],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-DQWEBHPc.js'))
			},
			{
				id: "/api/client-log",
				pattern: /^\/api\/client-log\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-Dyy0iFyJ.js'))
			},
			{
				id: "/api/client-stream",
				pattern: /^\/api\/client-stream\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-TkorSz6O.js'))
			},
			{
				id: "/api/config",
				pattern: /^\/api\/config\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-6PR4L8XF.js'))
			},
			{
				id: "/api/generate-pdf",
				pattern: /^\/api\/generate-pdf\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-yjBnh1e-.js'))
			},
			{
				id: "/api/health",
				pattern: /^\/api\/health\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-BN3BHFug.js'))
			},
			{
				id: "/api/plugin-action",
				pattern: /^\/api\/plugin-action\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-wtggG51L.js'))
			},
			{
				id: "/api/plugin-asset",
				pattern: /^\/api\/plugin-asset\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-jqgf4s_1.js'))
			},
			{
				id: "/api/refresh",
				pattern: /^\/api\/refresh\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-BZsGAZoc.js'))
			},
			{
				id: "/api/scoreboard",
				pattern: /^\/api\/scoreboard\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-C7LVyE_w.js'))
			},
			{
				id: "/api/status",
				pattern: /^\/api\/status\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-B2tQIhUc.js'))
			},
			{
				id: "/api/test-athlete-getters",
				pattern: /^\/api\/test-athlete-getters\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-C4TPwIP7.js'))
			},
			{
				id: "/config",
				pattern: /^\/config\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-Czph2Ox1.js'))
			},
			{
				id: "/database",
				pattern: /^\/database\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-BwypTk_m.js'))
			},
			{
				id: "/favicon.png",
				pattern: /^\/favicon\.png\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-BnqoTiBm.js'))
			},
			{
				id: "/local/flags/[filename]",
				pattern: /^\/local\/flags\/([^/]+?)\/?$/,
				params: [{"name":"filename","optional":false,"rest":false,"chained":false}],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-B3ISXM1O.js'))
			},
			{
				id: "/local/[...plugin]/files/[file]",
				pattern: /^\/local(?:\/([^]*))?\/files\/([^/]+?)\/?$/,
				params: [{"name":"plugin","optional":false,"rest":true,"chained":true},{"name":"file","optional":false,"rest":false,"chained":false}],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-X8Ig01RO.js'))
			},
			{
				id: "/plugins/[...path]",
				pattern: /^\/plugins(?:\/([^]*))?\/?$/,
				params: [{"name":"path","optional":false,"rest":true,"chained":true}],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-DBmMQHuf.js'))
			},
			{
				id: "/robots.txt",
				pattern: /^\/robots\.txt\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-B88Adt7x.js'))
			},
			{
				id: "/ws",
				pattern: /^\/ws\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-Bmt--Tfo.js'))
			},
			{
				id: "/[...scoreboard=scoreboard]",
				pattern: /^(?:\/([^]*))?\/?$/,
				params: [{"name":"scoreboard","matcher":"scoreboard","optional":false,"rest":true,"chained":true}],
				page: { layouts: [0,], errors: [1,], leaf: 3 },
				endpoint: null
			}
		],
		prerendered_routes: new Set([]),
		matchers: async () => {
			const { match: scoreboard } = await import ('./chunks/scoreboard-YLS3-4j4.js');
			return { scoreboard };
		},
		server_assets: {"_app/immutable/assets/Athletes_A4.D8bXVXxs.xlsx":57278,"_app/immutable/assets/Coaches_A4.dfXIaauA.xlsx":51749,"_app/immutable/assets/TOs_A4.DDGAWMGC.xlsx":51753,"_app/immutable/assets/background.ClE4Rdar.svg":1194}
	}
}
})();

const prerendered = new Set([]);

const base = "";

export { base, manifest, prerendered };
//# sourceMappingURL=manifest.js.map
