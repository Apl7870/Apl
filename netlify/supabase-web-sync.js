(function () {
  "use strict";

  var cfg = window.__ARPAN_SUPABASE__ || {};
  var rawUrl = String(cfg.url || "").trim().replace(/\/+$/, "");
  var rawKey = String(cfg.key || "").trim();

  var isConfigured =
    rawUrl.indexOf("https://") === 0 &&
    rawUrl.indexOf(".supabase.co") !== -1 &&
    rawUrl.toUpperCase().indexOf("YOUR_PROJECT_ID") === -1 &&
    rawKey.length > 0 &&
    rawKey.toUpperCase().indexOf("YOUR_SUPABASE_PUBLISHABLE_KEY") === -1;

  var WATCHED_KEY_RE =
    /^(lab-hist|lab-patients|arpan-refby-names|lab-daily|arpan-billing-history-v166|arpan-test-rates-v166|lab-cfg-v3|arpan-lab-info-v3)$/;

  var state = {
    syncing: false,
    lastText: isConfigured ? "Supabase ready" : "Local storage only",
    isError: false,
    open: false,
    lastSyncedAt: "",
  };

  var autoTimer = null;
  var ui = {};

  function parseJsonArraySafe(raw) {
    if (!raw || typeof raw !== "string") return [];
    var trimmed = raw.trim();
    if (trimmed.charAt(0) !== "[") return [];
    try {
      var parsed = JSON.parse(trimmed);
      return Array.isArray(parsed) ? parsed : [];
    } catch (_e) {
      return [];
    }
  }

  function exportAllStorage() {
    if (typeof window.__arpanExportStorage === "function") {
      try {
        return JSON.parse(window.__arpanExportStorage());
      } catch (_e) {}
    }
    var out = {};
    for (var i = 0; i < localStorage.length; i++) {
      var k = localStorage.key(i);
      if (k) out[k] = localStorage.getItem(k);
    }
    return out;
  }

  async function stableKey(prefix, source) {
    var text = String(source || "");
    if (window.crypto && window.crypto.subtle && window.TextEncoder) {
      var buf = new TextEncoder().encode(text);
      var digest = await window.crypto.subtle.digest("SHA-256", buf);
      var bytes = new Uint8Array(digest);
      var hex = "";
      for (var i = 0; i < 10 && i < bytes.length; i++) {
        hex += bytes[i].toString(16).padStart(2, "0");
      }
      return prefix + "_" + hex;
    }
    var h = 2166136261;
    for (var j = 0; j < text.length; j++) {
      h ^= text.charCodeAt(j);
      h = Math.imul(h, 16777619);
    }
    return prefix + "_" + (h >>> 0).toString(16).padStart(8, "0");
  }

  async function supabaseRequest(method, pathAndQuery, bodyObj, prefer) {
    var headers = {
      apikey: rawKey,
      Authorization: "Bearer " + rawKey,
      Accept: "application/json",
    };
    if (bodyObj !== null && bodyObj !== undefined) {
      headers["Content-Type"] = "application/json; charset=utf-8";
    }
    if (prefer) {
      headers.Prefer = prefer;
    }
    var res = await fetch(rawUrl + "/rest/v1/" + pathAndQuery, {
      method: method,
      headers: headers,
      body:
        bodyObj !== null && bodyObj !== undefined
          ? JSON.stringify(bodyObj)
          : undefined,
    });
    var text = await res.text();
    if (!res.ok) {
      throw new Error(
        "HTTP " + res.status + (text ? ": " + text.slice(0, 160) : "")
      );
    }
    return text;
  }

  async function upsertRows(table, onConflict, rows) {
    if (!rows.length) return;
    await supabaseRequest(
      "POST",
      table + "?on_conflict=" + encodeURIComponent(onConflict),
      rows,
      "resolution=merge-duplicates,return=minimal"
    );
  }

  function formatTimeNow() {
    try {
      return new Date().toLocaleTimeString([], {
        hour: "2-digit",
        minute: "2-digit",
      });
    } catch (_e) {
      return "";
    }
  }

  function setStatus(text, isError) {
    state.lastText = text;
    state.isError = Boolean(isError);
    render();
  }

  async function pushWorkspaceData() {
    if (!isConfigured) {
      setStatus(
        "Set SUPABASE_URL & SUPABASE_PUBLISHABLE_KEY in Netlify env vars.",
        true
      );
      return;
    }
    if (state.syncing) return;
    state.syncing = true;
    setStatus("Syncing to Supabase…", false);

    try {
      var storage = exportAllStorage();
      var nowIso = new Date().toISOString();
      var doctorCounts = { Self: 0 };

      var patientsArr = parseJsonArraySafe(storage["lab-patients"] || "[]");
      var patientRows = [];
      for (var i = 0; i < patientsArr.length; i++) {
        var p = patientsArr[i];
        if (!p || typeof p !== "object") continue;
        var pName = String(p.pn || p.name || "").trim();
        var pid = String(p.pid || p.id || "").trim();
        var rb = String(p.rb || p.referredBy || "Self").trim() || "Self";
        doctorCounts[rb] = (doctorCounts[rb] || 0) + 1;
        var pKey = await stableKey(
          "pat",
          pid + "|" + pName + "|" + String(p.ph || p.phone || "") + "|" + i
        );
        patientRows.push({
          patient_key: pKey,
          patient_code: pid || "PT-" + (i + 1),
          full_name: pName || "Unknown Patient",
          age: String(p.ag || p.age || ""),
          gender: String(p.gd || p.gender || ""),
          phone: String(p.ph || p.phone || ""),
          referred_by: rb,
          details_json: p,
          updated_at: nowIso,
        });
      }

      var histArr = parseJsonArraySafe(storage["lab-hist"] || "[]");
      var reportRows = [];
      for (var j = 0; j < histArr.length; j++) {
        var r = histArr[j];
        if (!r || typeof r !== "object") continue;
        var rpName = String(r.pn || r.patientName || "").trim();
        var rpid = String(r.pid || "").trim();
        var dt = String(r.dt || r.date || "").trim();
        var ag = String(r.ag || "").trim();
        var gd = String(r.gd || "").trim();
        var rrb = String(r.rb || r.referredBy || "Self").trim() || "Self";
        doctorCounts[rrb] = (doctorCounts[rrb] || 0) + 1;
        var dept = String(
          r.cl || r.department || r.title || "Laboratory Report"
        );
        var rKey = await stableKey(
          "rpt",
          String(r.id || "") + "|" + rpid + "|" + rpName + "|" + dt + "|" + j
        );
        reportRows.push({
          report_key: rKey,
          patient_name: rpName || "Unknown Patient",
          patient_code: rpid,
          age_gender: [ag, gd].filter(Boolean).join(" / "),
          referred_by: rrb,
          report_date: dt,
          department_summary: dept,
          complete_report_json: r,
          updated_at: nowIso,
        });
      }

      var refArr = parseJsonArraySafe(storage["arpan-refby-names"] || "[]");
      for (var k = 0; k < refArr.length; k++) {
        var docName = String(refArr[k] || "").trim();
        if (docName && !Object.prototype.hasOwnProperty.call(doctorCounts, docName)) {
          doctorCounts[docName] = 0;
        }
      }
      var doctorRows = Object.keys(doctorCounts).map(function (name) {
        return {
          doctor_name: name,
          total_cases: doctorCounts[name],
          details_json: {
            name: name,
            cases: doctorCounts[name],
            source: "ARPAN PATHO LAB",
          },
          updated_at: nowIso,
        };
      });

      var billsArr = parseJsonArraySafe(
        storage["arpan-billing-history-v166"] || "[]"
      );
      var billRows = [];
      for (var bIdx = 0; bIdx < billsArr.length; bIdx++) {
        var b = billsArr[bIdx];
        if (!b || typeof b !== "object") continue;
        var inv = String(
          b.invoice || b.billNo || b.id || "BILL-" + (bIdx + 1)
        );
        var bPatient = String(b.patient || b.pn || "");
        var total = Number(b.total != null ? b.total : b.netTotal || 0);
        var paid = Number(b.paid != null ? b.paid : b.paidAmount || 0);
        if (!isFinite(total)) total = 0;
        if (!isFinite(paid)) paid = 0;
        var due = Number(
          b.due != null ? b.due : Math.max(0, total - paid)
        );
        if (!isFinite(due)) due = 0;
        var bKey = await stableKey("bill", inv + "|" + bPatient + "|" + bIdx);
        billRows.push({
          bill_key: bKey,
          invoice_no: inv,
          patient_name: bPatient,
          total_amount: total,
          paid_amount: paid,
          due_amount: due,
          bill_json: b,
          updated_at: nowIso,
        });
      }

      await upsertRows("arpan_patients", "patient_key", patientRows);
      await upsertRows("arpan_referral_doctors", "doctor_name", doctorRows);
      await upsertRows("arpan_reports_history", "report_key", reportRows);
      await upsertRows("arpan_billing_history", "bill_key", billRows);

      await upsertRows("arpan_workspace_snapshots", "snapshot_id", [
        {
          snapshot_id: "latest",
          lab_name: "ARPAN PATHO LAB",
          total_patients: patientRows.length,
          total_reports: reportRows.length,
          total_doctors: doctorRows.length,
          full_storage_json: { webLocalStorage: storage },
          updated_by: "Web Workspace (Netlify)",
          updated_at: nowIso,
        },
      ]);

      state.lastSyncedAt = formatTimeNow();
      setStatus(
        "Synced " +
          patientRows.length +
          " patients, " +
          reportRows.length +
          " reports, " +
          doctorRows.length +
          " doctors" +
          (state.lastSyncedAt ? " (" + state.lastSyncedAt + ")" : ""),
        false
      );
    } catch (err) {
      setStatus(
        "Sync failed: " + (err && err.message ? err.message : "Network error"),
        true
      );
    } finally {
      state.syncing = false;
      render();
    }
  }

  async function pullLatestSnapshot() {
    if (!isConfigured) {
      setStatus(
        "Set SUPABASE_URL & SUPABASE_PUBLISHABLE_KEY in Netlify env vars.",
        true
      );
      return;
    }
    if (state.syncing) return;
    if (
      !window.confirm(
        "Restore latest cloud snapshot from Supabase? This will overwrite local data in this browser and reload the page."
      )
    ) {
      return;
    }
    state.syncing = true;
    setStatus("Restoring from Supabase…", false);
    try {
      var body = await supabaseRequest(
        "GET",
        "arpan_workspace_snapshots?snapshot_id=eq.latest&select=full_storage_json,updated_at&limit=1",
        null
      );
      var arr = JSON.parse(body);
      if (!Array.isArray(arr) || !arr.length) {
        setStatus("No cloud snapshot found yet.", true);
        return;
      }
      var payload = arr[0] && arr[0].full_storage_json;
      var webStorage = payload && payload.webLocalStorage;
      if (!webStorage || typeof webStorage !== "object") {
        setStatus("Cloud snapshot has no web workspace data.", true);
        return;
      }
      if (typeof window.__arpanImportStorage === "function") {
        window.__arpanImportStorage(JSON.stringify(webStorage));
      } else {
        Object.keys(webStorage).forEach(function (k) {
          localStorage.setItem(k, webStorage[k]);
        });
        window.location.reload();
      }
    } catch (err) {
      setStatus(
        "Restore failed: " +
          (err && err.message ? err.message : "Network error"),
        true
      );
    } finally {
      state.syncing = false;
      render();
    }
  }

  function installAutoSyncHook() {
    if (!isConfigured) return;
    try {
      var origSet = Storage.prototype.setItem;
      Storage.prototype.setItem = function (k, v) {
        origSet.call(this, k, v);
        if (this === window.localStorage && WATCHED_KEY_RE.test(String(k))) {
          clearTimeout(autoTimer);
          autoTimer = setTimeout(function () {
            pushWorkspaceData();
          }, 4000);
        }
      };
    } catch (_e) {}
  }

  function injectStyles() {
    if (document.getElementById("arpan-cloud-sync-css")) return;
    var style = document.createElement("style");
    style.id = "arpan-cloud-sync-css";
    style.textContent = [
      "#arpan-cloud-pill{position:fixed;right:14px;bottom:14px;z-index:190000;display:inline-flex;align-items:center;gap:8px;min-height:40px;padding:0 14px;border:1px solid rgba(255,255,255,0.28);border-radius:999px;background:#0b3b68;color:#fff;font:600 12px/1 system-ui,-apple-system,Segoe UI,Roboto,sans-serif;box-shadow:0 8px 24px rgba(4,24,46,0.32);cursor:pointer;user-select:none;}",
      "#arpan-cloud-pill:hover{background:#0d4d88;}",
      "#arpan-cloud-dot{width:8px;height:8px;border-radius:50%;background:#94a3b8;flex:0 0 8px;}",
      "#arpan-cloud-dot.ok{background:#22c55e;}",
      "#arpan-cloud-dot.err{background:#ef4444;}",
      "#arpan-cloud-dot.busy{background:#38bdf8;}",
      "#arpan-cloud-panel{position:fixed;right:14px;bottom:62px;z-index:190000;width:290px;max-width:calc(100vw - 28px);padding:14px;border-radius:14px;border:1px solid rgba(11,59,104,0.2);background:#f8fbff;color:#0f2942;font:13px/1.4 system-ui,-apple-system,Segoe UI,Roboto,sans-serif;box-shadow:0 16px 36px rgba(4,24,46,0.28);}",
      "#arpan-cloud-panel[hidden]{display:none!important;}",
      ".ac-head{display:flex;align-items:center;justify-content:space-between;margin-bottom:8px;}",
      ".ac-title{font-weight:700;font-size:13px;color:#0b3b68;}",
      ".ac-close{border:0;background:transparent;color:#475569;font-size:18px;line-height:1;cursor:pointer;padding:2px 6px;border-radius:6px;}",
      ".ac-close:hover{background:#e2ecf6;}",
      ".ac-status{font-size:12px;color:#334155;background:#eef5fc;border-radius:8px;padding:8px 10px;margin-bottom:10px;word-break:break-word;}",
      ".ac-status.err{background:#fef2f2;color:#991b1b;}",
      ".ac-actions{display:flex;gap:8px;}",
      ".ac-btn{flex:1;min-height:36px;border:0;border-radius:8px;font:600 12px/1 system-ui,-apple-system,Segoe UI,Roboto,sans-serif;cursor:pointer;}",
      ".ac-btn.primary{background:#0b5fa5;color:#fff;}",
      ".ac-btn.primary:hover{background:#094d87;}",
      ".ac-btn.secondary{background:#e2ecf6;color:#0f2942;}",
      ".ac-btn.secondary:hover{background:#d0e0f0;}",
      ".ac-btn:disabled{opacity:0.55;cursor:not-allowed;}",
      "@media print{#arpan-cloud-pill,#arpan-cloud-panel{display:none!important;}}",
    ].join("\n");
    document.head.appendChild(style);
  }

  function render() {
    if (!ui.dot || !ui.status) return;
    ui.dot.className = state.syncing
      ? "busy"
      : state.isError
        ? "err"
        : isConfigured
          ? "ok"
          : "";
    ui.pillLabel.textContent = state.syncing
      ? "Syncing…"
      : isConfigured
        ? "Cloud Sync"
        : "Offline";
    ui.status.textContent = state.lastText;
    ui.status.className = state.isError ? "ac-status err" : "ac-status";
    ui.panel.hidden = !state.open;
    ui.syncBtn.disabled = state.syncing || !isConfigured;
    ui.restoreBtn.disabled = state.syncing || !isConfigured;
  }

  function mountUi() {
    // Only mount in regular browser sessions (Android WebView uses native sync UI)
    if (window.AndroidLabBridge) return;
    if (document.getElementById("arpan-cloud-pill")) return;

    injectStyles();

    var pill = document.createElement("button");
    pill.id = "arpan-cloud-pill";
    pill.type = "button";
    pill.setAttribute("aria-label", "Supabase cloud sync controls");

    var dot = document.createElement("span");
    dot.id = "arpan-cloud-dot";
    var pillLabel = document.createElement("span");
    pill.appendChild(dot);
    pill.appendChild(pillLabel);

    var panel = document.createElement("div");
    panel.id = "arpan-cloud-panel";
    panel.hidden = true;

    var head = document.createElement("div");
    head.className = "ac-head";
    var title = document.createElement("span");
    title.className = "ac-title";
    title.textContent = "Supabase Cloud Sync";
    var closeBtn = document.createElement("button");
    closeBtn.className = "ac-close";
    closeBtn.type = "button";
    closeBtn.textContent = "×";
    closeBtn.setAttribute("aria-label", "Close cloud sync panel");
    head.appendChild(title);
    head.appendChild(closeBtn);

    var status = document.createElement("div");
    status.className = "ac-status";

    var actions = document.createElement("div");
    actions.className = "ac-actions";

    var syncBtn = document.createElement("button");
    syncBtn.className = "ac-btn primary";
    syncBtn.type = "button";
    syncBtn.textContent = "Sync Now";

    var restoreBtn = document.createElement("button");
    restoreBtn.className = "ac-btn secondary";
    restoreBtn.type = "button";
    restoreBtn.textContent = "Restore";

    actions.appendChild(syncBtn);
    actions.appendChild(restoreBtn);

    panel.appendChild(head);
    panel.appendChild(status);
    panel.appendChild(actions);

    pill.addEventListener("click", function () {
      state.open = !state.open;
      render();
    });
    closeBtn.addEventListener("click", function () {
      state.open = false;
      render();
    });
    syncBtn.addEventListener("click", function () {
      pushWorkspaceData();
    });
    restoreBtn.addEventListener("click", function () {
      pullLatestSnapshot();
    });

    document.body.appendChild(panel);
    document.body.appendChild(pill);

    ui = {
      pill: pill,
      dot: dot,
      pillLabel: pillLabel,
      panel: panel,
      status: status,
      syncBtn: syncBtn,
      restoreBtn: restoreBtn,
    };

    render();
  }

  function init() {
    installAutoSyncHook();
    mountUi();
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();
