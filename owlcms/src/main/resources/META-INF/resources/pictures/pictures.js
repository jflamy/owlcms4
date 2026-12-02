(function () {
  "use strict";

  const DB_NAME = "owlcms-pictures";
  const DB_VERSION = 1;
  let db;
  let athletes = [];
  let selectedAthlete = null;
  let pendingImage = null;
  let pendingThumbnail = null;

  const accessToken = document.querySelector("#accessToken");
  const rosterStatus = document.querySelector("#rosterStatus");
  const athleteSearch = document.querySelector("#athleteSearch");
  const athleteResults = document.querySelector("#athleteResults");
  const selectedAthleteElement = document.querySelector("#selectedAthlete");
  const photoFile = document.querySelector("#photoFile");
  const preview = document.querySelector("#preview");
  const queuePhoto = document.querySelector("#queuePhoto");
  const queueStatus = document.querySelector("#queueStatus");
  const queueList = document.querySelector("#queueList");

  accessToken.value = sessionStorage.getItem("owlcms-picture-token") || "";

  function openDatabase() {
    return new Promise((resolve, reject) => {
      const request = indexedDB.open(DB_NAME, DB_VERSION);
      request.onupgradeneeded = () => {
        const database = request.result;
        if (!database.objectStoreNames.contains("meta")) {
          database.createObjectStore("meta", { keyPath: "key" });
        }
        if (!database.objectStoreNames.contains("queue")) {
          database.createObjectStore("queue", { keyPath: "uploadId" });
        }
      };
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
    });
  }

  function transaction(storeName, mode, action) {
    return new Promise((resolve, reject) => {
      const tx = db.transaction(storeName, mode);
      const store = tx.objectStore(storeName);
      let result;
      tx.oncomplete = () => resolve(result);
      tx.onerror = () => reject(tx.error);
      tx.onabort = () => reject(tx.error);
      try {
        const request = action(store);
        if (request && typeof request === "object" && "onsuccess" in request) {
          request.onsuccess = () => {
            result = request.result;
          };
        }
      } catch (error) {
        reject(error);
        tx.abort();
      }
    });
  }

  function getAll(storeName) {
    return transaction(storeName, "readonly", store => {
      return store.getAll();
    });
  }

  function put(storeName, value) {
    return transaction(storeName, "readwrite", store => {
      store.put(value);
    });
  }

  function remove(storeName, key) {
    return transaction(storeName, "readwrite", store => {
      store.delete(key);
    });
  }

  function authorizedFetch(url, options) {
    const token = accessToken.value.trim();
    if (token) {
      sessionStorage.setItem("owlcms-picture-token", token);
    } else {
      sessionStorage.removeItem("owlcms-picture-token");
    }
    const headers = new Headers(options && options.headers);
    if (token) {
      headers.set("Authorization", "Bearer " + token);
    }
    return fetch(url, Object.assign({}, options, { headers }));
  }

  async function loadAthletes() {
    rosterStatus.textContent = "Loading...";
    try {
      const response = await authorizedFetch("/pictures/athletes");
      if (!response.ok) {
        throw new Error(await response.text());
      }
      const data = await response.json();
      athletes = data.athletes || [];
      await put("meta", { key: "roster", athletes, loadedAt: data.loadedAt });
      rosterStatus.textContent = athletes.length + " athletes loaded";
      renderAthletes();
    } catch (error) {
      rosterStatus.textContent = "Load failed: " + error.message;
    }
  }

  function normalize(text) {
    return String(text || "").toLocaleLowerCase();
  }

  function renderAthletes() {
    const query = normalize(athleteSearch.value);
    const matches = !query ? athletes.slice(0, 30) : athletes.filter(athlete => {
      const haystack = [
        athlete.name,
        athlete.lastName,
        athlete.firstName,
        athlete.membership,
        athlete.pictureKey,
        athlete.team,
        athlete.startNumber
      ].map(normalize).join(" ");
      return haystack.includes(query);
    }).slice(0, 50);

    athleteResults.replaceChildren();
    for (const athlete of matches) {
      const button = document.createElement("button");
      button.type = "button";
      button.className = "athlete";
      button.textContent = [
        athlete.startNumber ? "#" + athlete.startNumber : "",
        athlete.name || [athlete.firstName, athlete.lastName].filter(Boolean).join(" "),
        athlete.team,
        athlete.membership ? "Membership " + athlete.membership : ""
      ].filter(Boolean).join(" - ");
      button.addEventListener("click", () => {
        selectedAthlete = athlete;
        selectedAthleteElement.textContent =
          (athlete.name || athlete.membership) +
          (athlete.membership ? " (" + athlete.membership + ")" : "");
        athleteResults.replaceChildren();
      });
      athleteResults.appendChild(button);
    }
  }

  async function resizeImage(file) {
    let bitmap;
    try {
      bitmap = await createImageBitmap(file, { imageOrientation: "from-image" });
    } catch (error) {
      bitmap = await new Promise((resolve, reject) => {
        const image = new Image();
        image.onload = () => resolve(image);
        image.onerror = () => reject(new Error("The selected image could not be decoded"));
        image.src = URL.createObjectURL(file);
      });
    }

    const sourceWidth = bitmap.naturalWidth || bitmap.width;
    const sourceHeight = bitmap.naturalHeight || bitmap.height;
    if (!sourceWidth || !sourceHeight) {
      throw new Error("The selected image has no dimensions");
    }
    const scale = Math.min(1440 / sourceWidth, 2160 / sourceHeight);
    const width = Math.max(1, Math.round(sourceWidth * scale));
    const height = Math.max(1, Math.round(sourceHeight * scale));
    const canvas = document.createElement("canvas");
    canvas.width = width;
    canvas.height = height;
    const context = canvas.getContext("2d", { alpha: false });
    context.fillStyle = "#ffffff";
    context.fillRect(0, 0, width, height);
    context.drawImage(bitmap, 0, 0, width, height);
    if (typeof bitmap.close === "function") {
      bitmap.close();
    }

    preview.width = width;
    preview.height = height;
    preview.hidden = false;
    const previewContext = preview.getContext("2d", { alpha: false });
    previewContext.drawImage(canvas, 0, 0);

    return new Promise((resolve, reject) => {
      canvas.toBlob(blob => blob ? resolve(blob) : reject(new Error("JPEG encoding failed")),
        "image/jpeg", 0.82);
    });
  }

  async function onPhotoSelected() {
    const file = photoFile.files && photoFile.files[0];
    if (!file) {
      pendingImage = null;
      pendingThumbnail = null;
      preview.hidden = true;
      queuePhoto.disabled = true;
      return;
    }
    try {
      queuePhoto.disabled = true;
      pendingImage = await resizeImage(file);
      const thumbnailCanvas = document.createElement("canvas");
      thumbnailCanvas.width = 180;
      const ratio = preview.height / preview.width;
      thumbnailCanvas.height = Math.round(180 * ratio);
      thumbnailCanvas.getContext("2d").drawImage(preview, 0, 0,
        thumbnailCanvas.width, thumbnailCanvas.height);
      pendingThumbnail = await new Promise(resolve => {
        thumbnailCanvas.toBlob(resolve, "image/jpeg", 0.72);
      });
      queuePhoto.disabled = !selectedAthlete;
    } catch (error) {
      pendingImage = null;
      pendingThumbnail = null;
      preview.hidden = true;
      queuePhoto.disabled = true;
      alert(error.message);
    }
  }

  async function queueSelectedPhoto() {
    if (!selectedAthlete || !pendingImage) {
      return;
    }
    const uploadId = (crypto.randomUUID && crypto.randomUUID()) ||
      Date.now() + "-" + Math.random().toString(16).slice(2);
    await put("queue", {
      uploadId,
      athleteId: selectedAthlete.id,
      membership: selectedAthlete.pictureKey || selectedAthlete.membership,
      athleteName: selectedAthlete.name,
      image: pendingImage,
      thumbnail: pendingThumbnail,
      status: "pending",
      capturedAt: Date.now(),
      attemptCount: 0,
      lastError: ""
    });
    pendingImage = null;
    pendingThumbnail = null;
    photoFile.value = "";
    preview.hidden = true;
    queuePhoto.disabled = true;
    await renderQueue();
  }

  function blobUrl(blob) {
    return blob ? URL.createObjectURL(blob) : "";
  }

  async function renderQueue() {
    const items = await getAll("queue");
    items.sort((a, b) => b.capturedAt - a.capturedAt);
    const counts = items.reduce((result, item) => {
      result[item.status] = (result[item.status] || 0) + 1;
      return result;
    }, {});
    queueStatus.textContent =
      (counts.pending || 0) + " pending, " +
      (counts.failed || 0) + " failed, " +
      (counts.uploaded || 0) + " uploaded";
    queueList.replaceChildren();

    for (const item of items) {
      const row = document.createElement("div");
      row.className = "queueItem";
      const image = document.createElement("img");
      if (item.thumbnail) {
        image.src = blobUrl(item.thumbnail);
      }
      const details = document.createElement("div");
      const title = document.createElement("strong");
      title.textContent = item.athleteName || "Membership " + item.membership;
      const status = document.createElement("div");
      status.textContent = item.status + (item.lastError ? " - " + item.lastError : "");
      const actions = document.createElement("div");
      actions.className = "queueActions";
      const upload = document.createElement("button");
      upload.type = "button";
      upload.textContent = "Upload";
      upload.disabled = item.status === "uploading";
      upload.addEventListener("click", () => uploadItems([item]));
      const reassign = document.createElement("button");
      reassign.type = "button";
      reassign.textContent = "Reassign";
      reassign.addEventListener("click", () => reassignItem(item));
      const removeButton = document.createElement("button");
      removeButton.type = "button";
      removeButton.textContent = "Delete";
      removeButton.addEventListener("click", async () => {
        if (confirm("Delete this queued photo?")) {
          await remove("queue", item.uploadId);
          await renderQueue();
        }
      });
      actions.append(upload, reassign, removeButton);
      details.append(title, status, actions);
      row.append(image, details);
      queueList.appendChild(row);
    }
  }

  async function reassignItem(item) {
    const query = prompt("Membership or name:");
    if (!query) {
      return;
    }
    const match = athletes.find(athlete => {
      const needle = normalize(query);
      return normalize(athlete.membership) === needle ||
        normalize(athlete.pictureKey) === needle ||
        normalize(athlete.name).includes(needle);
    });
    if (!match) {
      alert("Athlete not found");
      return;
    }
    item.athleteId = match.id;
    item.membership = match.pictureKey || match.membership;
    item.athleteName = match.name;
    item.status = "pending";
    item.lastError = "";
    await put("queue", item);
    await renderQueue();
  }

  async function uploadItems(items) {
    for (const original of items) {
      const current = (await getAll("queue")).find(item => item.uploadId === original.uploadId);
      if (!current) {
        continue;
      }
      current.status = "uploading";
      current.attemptCount = (current.attemptCount || 0) + 1;
      current.lastError = "";
      await put("queue", current);
      await renderQueue();

      try {
        const form = new FormData();
        form.set("uploadId", current.uploadId);
        form.set("athleteId", String(current.athleteId));
        form.set("membership", current.membership || "");
        form.set("image", current.image, current.uploadId + ".jpg");
        const response = await authorizedFetch("/pictures/upload", {
          method: "POST",
          body: form
        });
        if (!response.ok) {
          throw new Error(await response.text());
        }
        await remove("queue", current.uploadId);
      } catch (error) {
        current.status = "failed";
        current.lastError = error.message;
        await put("queue", current);
      }
      await renderQueue();
    }
  }

  async function uploadAll(statusFilter) {
    const items = await getAll("queue");
    const selected = items.filter(item =>
      statusFilter ? item.status === statusFilter : item.status !== "uploaded");
    await uploadItems(selected);
  }

  async function clearQueue() {
    const items = await getAll("queue");
    if (items.length === 0) {
      return;
    }
    if (!confirm("Clear all " + items.length + " queued photos?")) {
      return;
    }
    await transaction("queue", "readwrite", store => {
      store.clear();
    });
    await renderQueue();
  }

  document.querySelector("#loadAthletes").addEventListener("click", loadAthletes);
  athleteSearch.addEventListener("input", renderAthletes);
  photoFile.addEventListener("change", onPhotoSelected);
  queuePhoto.addEventListener("click", queueSelectedPhoto);
  document.querySelector("#uploadAll").addEventListener("click", () => uploadAll(null));
  document.querySelector("#retryFailed").addEventListener("click", () => uploadAll("failed"));
  document.querySelector("#clearQueue").addEventListener("click", clearQueue);

  openDatabase().then(async database => {
    db = database;
    const roster = await transaction("meta", "readonly", store => store.get("roster"));
    if (roster) {
      athletes = roster.athletes || [];
      rosterStatus.textContent =
        athletes.length + " athletes loaded " +
        new Date(roster.loadedAt).toLocaleString();
    }
    const interrupted = await getAll("queue");
    for (const item of interrupted) {
      if (item.status === "uploading") {
        item.status = "pending";
        item.lastError = "Upload interrupted";
        await put("queue", item);
      }
    }
    await renderQueue();
  }).catch(error => {
    alert("Browser storage unavailable: " + error.message);
  });
})();
