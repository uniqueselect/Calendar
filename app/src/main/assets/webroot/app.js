(function () {
    var DEFAULT_THEME = "#F43F5E";
    var STORAGE_THEME = "uniqueSelectCalendar.theme";
    var STORAGE_WEEK = "uniqueSelectCalendar.weekStart";

    var SUPPORT = {
        btc: { label: "BTC Network (Native SegWit)", address: "bc1q7r5hnwsxkz9krrekkwvs0xalapumsjca27su4j" },
        bnb: { label: "BNB Smart Chain (BEP20)", address: "0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34" },
        polygon: { label: "Polygon Network (POL / MATIC)", address: "0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34" },
        ethereum: { label: "Ethereum Network (ERC20)", address: "0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34" },
        usdc: { label: "USDC · Ethereum / Polygon / BNB", address: "0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34" },
        usdt: { label: "USDT · Ethereum / Polygon / BNB", address: "0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34" }
    };

    var MONTHS = [
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    ];
    var MONTHS_SHORT = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
    var DAYS_SHORT = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];

    var CAT_LABELS = {
        personal: "Personal",
        work: "Work",
        birthday: "Birthday",
        health: "Health",
        task: "Task",
        device: "Device"
    };

    var CAT_COLORS = {
        work: "#38BDF8",
        birthday: "#F59E0B",
        health: "#10B981",
        task: "#A78BFA",
        device: "#60A5FA"
    };

    var REMINDER_LABELS = {
        "-1": "No reminder",
        "0": "At start time",
        "10": "10 min before",
        "30": "30 min before",
        "60": "1 hour before",
        "1440": "1 day before"
    };

    var REPEAT_LABELS = {
        none: "Does not repeat",
        daily: "Daily",
        weekly: "Weekly",
        monthly: "Monthly",
        yearly: "Yearly"
    };

    var todayDate = new Date();
    var viewYear = todayDate.getFullYear();
    var viewMonth = todayDate.getMonth() + 1;
    var selectedYmd = toYmd(todayDate);
    var weekStart = "sun";
    var agendaFilter = "upcoming";
    var editingEventId = "";
    var jumpYear = viewYear;
    var activeDetailEvent = null;
    var toastTimer = 0;

    var state = {
        hasRead: false,
        hasWrite: false,
        localBaseCount: 0,
        deviceCount: 0,
        events: [],
        calendars: []
    };

    function $(id) {
        return document.getElementById(id);
    }

    function pad2(n) {
        return (n < 10 ? "0" : "") + n;
    }

    function toYmd(d) {
        return d.getFullYear() + "-" + pad2(d.getMonth() + 1) + "-" + pad2(d.getDate());
    }

    function parseYmd(ymd) {
        if (!ymd || typeof ymd !== "string") return null;
        var p = ymd.split("-");
        if (p.length !== 3) return null;
        var y = parseInt(p[0], 10);
        var m = parseInt(p[1], 10);
        var d = parseInt(p[2], 10);
        if (isNaN(y) || isNaN(m) || isNaN(d)) return null;
        return new Date(y, m - 1, d);
    }

    function formatFriendlyDate(ymd) {
        var d = parseYmd(ymd);
        if (!d) return ymd;
        return DAYS_SHORT[d.getDay()] + ", " + MONTHS_SHORT[d.getMonth()] + " " + d.getDate() + ", " + d.getFullYear();
    }

    function formatShortDate(ymd) {
        var d = parseYmd(ymd);
        if (!d) return ymd;
        return DAYS_SHORT[d.getDay()] + ", " + MONTHS_SHORT[d.getMonth()] + " " + d.getDate();
    }

    function formatTime12(hm) {
        if (!hm || hm.indexOf(":") < 0) return "";
        var p = hm.split(":");
        var h = parseInt(p[0], 10);
        var m = parseInt(p[1], 10);
        if (isNaN(h) || isNaN(m)) return hm;
        var ampm = h >= 12 ? "PM" : "AM";
        var h12 = h % 12 || 12;
        return h12 + ":" + pad2(m) + " " + ampm;
    }

    function validHex(value) {
        var hex = (value || "").replace(/\s/g, "");
        if (hex && hex.charAt(0) !== "#") hex = "#" + hex;
        return /^#[0-9a-fA-F]{6}$/.test(hex) ? hex.toUpperCase() : null;
    }

    function applyTheme(value, save) {
        var hex = validHex(value);
        if (!hex) return false;
        var r = parseInt(hex.substr(1, 2), 16);
        var g = parseInt(hex.substr(3, 2), 16);
        var b = parseInt(hex.substr(5, 2), 16);
        var lum = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255;
        var onColor = lum > 0.58 ? "#0b0e17" : "#FFFFFF";

        var style = $("dynamicTheme");
        if (!style) {
            style = document.createElement("style");
            style.id = "dynamicTheme";
            document.getElementsByTagName("head")[0].appendChild(style);
        }

        style.textContent =
            ".accent-text,.brand-icon,.bottom-opt-btn svg,.crypto-coin-badge{color:" + hex + "!important;}" +
            ".accent-fill,.tab-badge,.day-cell.is-selected,.jump-month-btn.active,.week-opt.active{background-color:" + hex + "!important;border-color:" + hex + "!important;color:" + onColor + "!important;}" +
            ".state-on,.chip-accent,.filter-chip.active,.about-ver,.about-icon-badge,.detail-cat-badge,.btn-copy-crypto,.btn-grant-mini:not(.ready){background-color:rgba(" + r + "," + g + "," + b + ",0.16)!important;border-color:rgba(" + r + "," + g + "," + b + ",0.42)!important;color:" + hex + "!important;}" +
            ".day-cell.is-today{border-color:rgba(" + r + "," + g + "," + b + ",0.65)!important;background-color:rgba(" + r + "," + g + "," + b + ",0.09)!important;}" +
            ".day-cell.is-today:not(.is-selected) .day-num{color:" + hex + "!important;}" +
            ".switch-mini input:checked + .slider-mini{background-color:" + hex + "!important;}" +
            ".compact-input:focus,.compact-select:focus{border-color:" + hex + "!important;}";

        if ($("themePreview")) $("themePreview").style.backgroundColor = hex;
        if ($("themeHex")) $("themeHex").value = hex;

        if (save) {
            try { localStorage.setItem(STORAGE_THEME, hex); } catch (ignored) {}
            if (window.AndroidCalendar && window.AndroidCalendar.saveThemeColor) {
                window.AndroidCalendar.saveThemeColor(hex);
            }
        }
        return true;
    }

    function showToast(msg) {
        var t = $("toast");
        t.textContent = msg;
        t.className = "toast show";
        window.clearTimeout(toastTimer);
        toastTimer = window.setTimeout(function () {
            t.className = "toast";
        }, 2200);
    }
    window.showToast = showToast;

    function openModal(id) {
        var el = $(id);
        if (!el) return;
        el.style.display = "flex";
        if (window.AndroidCalendar && window.AndroidCalendar.setModalOpen) {
            window.AndroidCalendar.setModalOpen(true);
        }
    }

    function closeModal(id) {
        var el = $(id);
        if (!el) return;
        el.style.display = "none";
        var anyOpen = false;
        var modals = document.querySelectorAll(".modal-overlay");
        for (var i = 0; i < modals.length; i++) {
            if (modals[i].style.display !== "none") {
                anyOpen = true;
                break;
            }
        }
        if (!anyOpen && window.AndroidCalendar && window.AndroidCalendar.setModalOpen) {
            window.AndroidCalendar.setModalOpen(false);
        }
    }

    window.closeTopModal = function () {
        var ids = ["detailModal", "jumpModal", "syncModal", "themeModal", "aboutModal"];
        for (var i = 0; i < ids.length; i++) {
            var m = $(ids[i]);
            if (m && m.style.display !== "none") {
                closeModal(ids[i]);
                return;
            }
        }
    };

    function switchTab(tabId) {
        var panels = document.querySelectorAll(".tab-panel");
        for (var i = 0; i < panels.length; i++) {
            panels[i].className = panels[i].id === tabId ? "tab-panel active" : "tab-panel";
        }
        var btns = document.querySelectorAll(".tab-btn");
        for (var j = 0; j < btns.length; j++) {
            btns[j].className = btns[j].getAttribute("data-tab") === tabId ? "tab-btn active" : "tab-btn";
        }
    }

    function eventColor(ev) {
        if (ev.calColor) return ev.calColor;
        if (CAT_COLORS[ev.category]) return CAT_COLORS[ev.category];
        return validHex($("themeHex").value) || DEFAULT_THEME;
    }

    function formatEventTimeSpan(ev) {
        if (ev.allDay) return "All day";
        var s = formatTime12(ev.startTime);
        var e = formatTime12(ev.endTime);
        if (s && e) return s + " – " + e;
        return s || "Timed";
    }

    function loadData() {
        todayDate = new Date();
        if (window.AndroidCalendar && window.AndroidCalendar.getMonthData) {
            try {
                var raw = window.AndroidCalendar.getMonthData(viewYear, viewMonth);
                var parsed = JSON.parse(raw);
                state.hasRead = !!parsed.hasRead;
                state.hasWrite = !!parsed.hasWrite;
                state.localBaseCount = Number(parsed.localBaseCount || 0);
                state.deviceCount = Number(parsed.deviceCount || 0);
                state.events = parsed.events || [];
                state.calendars = parsed.calendars || [];
            } catch (ignored) {}
        }
        renderAll();
    }

    window.refreshCalendar = loadData;

    window.jumpToDateFromNative = function (ymd) {
        var d = parseYmd(ymd);
        if (!d) return;
        selectedYmd = ymd;
        viewYear = d.getFullYear();
        viewMonth = d.getMonth() + 1;
        switchTab("tab-month");
        loadData();
    };

    function getEventsByDateMap() {
        var map = {};
        for (var i = 0; i < state.events.length; i++) {
            var ev = state.events[i];
            if (!map[ev.dateYmd]) map[ev.dateYmd] = [];
            map[ev.dateYmd].push(ev);
        }
        return map;
    }

    function renderAll() {
        renderHero();
        renderMonthView();
        renderAgendaView();
        renderTargetCalendars();
        renderSyncModalStats();
    }

    function renderHero() {
        var todayYmd = toYmd(todayDate);
        var isToday = selectedYmd === todayYmd;
        $("heroDayPill").textContent = isToday ? "TODAY" : "SELECTED";
        $("heroDateTitle").textContent = formatFriendlyDate(selectedYmd);

        var dayCount = 0;
        var monthPrefix = viewYear + "-" + pad2(viewMonth) + "-";
        var monthCount = 0;
        var upcomingCount = 0;

        for (var i = 0; i < state.events.length; i++) {
            var ev = state.events[i];
            if (ev.dateYmd === selectedYmd) dayCount++;
            if (ev.dateYmd && ev.dateYmd.indexOf(monthPrefix) === 0) monthCount++;
            if (ev.dateYmd >= todayYmd) upcomingCount++;
        }

        $("chipDayEvents").textContent = dayCount + (dayCount === 1 ? " Event" : " Events");
        $("chipMonthEvents").textContent = monthCount + " in " + MONTHS_SHORT[viewMonth - 1];
        $("tabUpcomingBadge").textContent = String(upcomingCount);
        $("heroSyncBadge").textContent = state.hasRead ? "Device + Local" : "Private Local";
    }

    function renderMonthView() {
        var weekdayNames = weekStart === "mon"
            ? ["MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"]
            : ["SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"];
        var wRow = $("weekdayRow");
        while (wRow.firstChild) wRow.removeChild(wRow.firstChild);
        for (var w = 0; w < 7; w++) {
            var wc = document.createElement("div");
            wc.className = "weekday-cell";
            wc.textContent = weekdayNames[w];
            wRow.appendChild(wc);
        }

        var map = getEventsByDateMap();
        var grid = $("monthGrid");
        while (grid.firstChild) grid.removeChild(grid.firstChild);

        var firstOfMonth = new Date(viewYear, viewMonth - 1, 1);
        var startDow = firstOfMonth.getDay();
        var offset = weekStart === "mon" ? ((startDow + 6) % 7) : startDow;
        var gridStart = new Date(viewYear, viewMonth - 1, 1 - offset);
        var todayYmd = toYmd(todayDate);

        for (var i = 0; i < 42; i++) {
            var cellDate = new Date(gridStart.getFullYear(), gridStart.getMonth(), gridStart.getDate() + i);
            var cellYmd = toYmd(cellDate);
            var inMonth = (cellDate.getMonth() + 1) === viewMonth && cellDate.getFullYear() === viewYear;
            var isWeekend = cellDate.getDay() === 0 || cellDate.getDay() === 6;

            var cell = document.createElement("button");
            cell.type = "button";
            var cls = "day-cell";
            if (!inMonth) cls += " other-month";
            if (isWeekend) cls += " weekend";
            if (cellYmd === todayYmd) cls += " is-today";
            if (cellYmd === selectedYmd) cls += " is-selected";
            cell.className = cls;
            cell.setAttribute("data-ymd", cellYmd);

            var num = document.createElement("span");
            num.className = "day-num";
            num.textContent = String(cellDate.getDate());
            cell.appendChild(num);

            var dotsWrap = document.createElement("span");
            dotsWrap.className = "day-dots";
            var dayEvents = map[cellYmd] || [];
            var dotLimit = Math.min(dayEvents.length, 3);
            for (var d = 0; d < dotLimit; d++) {
                var dot = document.createElement("span");
                dot.className = "day-dot";
                dot.style.backgroundColor = eventColor(dayEvents[d]);
                dotsWrap.appendChild(dot);
            }
            cell.appendChild(dotsWrap);

            cell.addEventListener("click", (function (ymd, inCurr) {
                return function () {
                    selectedYmd = ymd;
                    if (!inCurr) {
                        var dt = parseYmd(ymd);
                        if (dt) {
                            viewYear = dt.getFullYear();
                            viewMonth = dt.getMonth() + 1;
                            loadData();
                            return;
                        }
                    }
                    renderHero();
                    renderMonthView();
                };
            })(cellYmd, inMonth));

            grid.appendChild(cell);
        }

        $("btnMonthPicker").textContent = MONTHS[viewMonth - 1] + " " + viewYear;

        // Selected Day Quick Event List
        var selectedEvents = map[selectedYmd] || [];
        $("selectedDayHeading").textContent = (selectedYmd === todayYmd ? "Today · " : "") + formatShortDate(selectedYmd);
        $("selectedDayCount").textContent = String(selectedEvents.length);

        var listBox = $("dayEventList");
        while (listBox.firstChild) listBox.removeChild(listBox.firstChild);

        if (selectedEvents.length === 0) {
            var empty = document.createElement("div");
            empty.className = "empty-compact";
            empty.textContent = "No events scheduled — tap + New below.";
            listBox.appendChild(empty);
            return;
        }

        for (var k = 0; k < selectedEvents.length; k++) {
            listBox.appendChild(makeEventRow(selectedEvents[k]));
        }
    }

    function makeEventRow(ev) {
        var btn = document.createElement("button");
        btn.type = "button";
        btn.className = "event-row";

        var bar = document.createElement("span");
        bar.className = "event-bar";
        bar.style.backgroundColor = eventColor(ev);

        var main = document.createElement("span");
        main.className = "event-main";

        var title = document.createElement("div");
        title.className = "event-title";
        title.textContent = ev.title || "(Untitled)";

        var subParts = [formatEventTimeSpan(ev)];
        if (ev.location) subParts.push(ev.location);
        if (ev.repeatRule && ev.repeatRule !== "none") subParts.push(REPEAT_LABELS[ev.repeatRule] || ev.repeatRule);
        var sub = document.createElement("div");
        sub.className = "event-sub";
        sub.textContent = subParts.join(" · ");

        main.appendChild(title);
        main.appendChild(sub);

        var pill = document.createElement("span");
        pill.className = "event-pill";
        if (ev.source === "device") {
            pill.textContent = "Device";
        } else if (ev.reminderMins >= 0) {
            pill.textContent = "🔔 " + (CAT_LABELS[ev.category] || "Local");
        } else {
            pill.textContent = CAT_LABELS[ev.category] || "Local";
        }

        btn.appendChild(bar);
        btn.appendChild(main);
        btn.appendChild(pill);

        btn.addEventListener("click", function () {
            openDetailModal(ev);
        });
        return btn;
    }

    function renderAgendaView() {
        var query = ($("agendaSearch").value || "").trim().toLowerCase();
        $("btnClearSearch").style.display = query ? "inline-block" : "none";
        var todayYmd = toYmd(todayDate);

        var filtered = [];
        for (var i = 0; i < state.events.length; i++) {
            var ev = state.events[i];
            if (agendaFilter === "upcoming" && ev.dateYmd < todayYmd) continue;
            if (agendaFilter === "reminders" && !(ev.reminderMins >= 0)) continue;
            if (agendaFilter === "local" && ev.source !== "local") continue;

            if (query) {
                var hay = ((ev.title || "") + " " + (ev.location || "") + " " + (ev.notes || "") + " " + (ev.calendarName || "")).toLowerCase();
                if (hay.indexOf(query) < 0) continue;
            }
            filtered.push(ev);
        }

        $("agendaShowing").textContent = filtered.length + " shown";

        var box = $("agendaList");
        while (box.firstChild) box.removeChild(box.firstChild);

        if (filtered.length === 0) {
            var empty = document.createElement("div");
            empty.className = "empty-state-box";
            var glyph = document.createElement("div");
            glyph.className = "empty-glyph";
            glyph.textContent = "◌";
            var msg = document.createElement("div");
            msg.className = "empty-title";
            msg.textContent = query ? "No matching events" : "No events in this view";
            empty.appendChild(glyph);
            empty.appendChild(msg);
            box.appendChild(empty);
            return;
        }

        var lastDate = "";
        for (var j = 0; j < filtered.length; j++) {
            var item = filtered[j];
            if (item.dateYmd !== lastDate) {
                lastDate = item.dateYmd;
                var head = document.createElement("div");
                head.className = "agenda-group-head" + (lastDate === todayYmd ? " is-today" : "");
                head.textContent = (lastDate === todayYmd ? "Today · " : "") + formatFriendlyDate(lastDate);
                box.appendChild(head);
            }
            box.appendChild(makeEventRow(item));
        }
    }

    function renderTargetCalendars() {
        var sel = $("selectTargetCal");
        var prev = sel.value;
        while (sel.firstChild) sel.removeChild(sel.firstChild);

        var localOpt = document.createElement("option");
        localOpt.value = "local";
        localOpt.textContent = "Private on Device";
        sel.appendChild(localOpt);

        if (state.hasWrite && state.calendars && state.calendars.length > 0) {
            for (var i = 0; i < state.calendars.length; i++) {
                var cal = state.calendars[i];
                var opt = document.createElement("option");
                opt.value = "cal_" + cal.id;
                opt.textContent = cal.name;
                sel.appendChild(opt);
            }
        }
        if (prev) sel.value = prev;
        if (!sel.value) sel.value = "local";
    }

    function renderSyncModalStats() {
        $("statLocalCount").textContent = String(state.localBaseCount || 0);
        $("statDeviceCount").textContent = String(state.deviceCount || 0);
        $("btnWeekSun").className = weekStart === "sun" ? "week-opt active" : "week-opt";
        $("btnWeekMon").className = weekStart === "mon" ? "week-opt active" : "week-opt";

        var permBtn = $("btnGrantCalendar");
        if (state.hasRead && state.hasWrite) {
            permBtn.textContent = "Synced";
            permBtn.className = "btn-grant-mini ready";
            $("permStatusText").textContent = "Device calendars connected";
        } else {
            permBtn.textContent = "Allow Access";
            permBtn.className = "btn-grant-mini";
            $("permStatusText").textContent = "Optional: show & edit system calendars";
        }
    }

    function openDetailModal(ev) {
        activeDetailEvent = ev;
        $("detailBadge").textContent = CAT_LABELS[ev.category] || "Event";
        $("detailSourcePill").textContent = ev.source === "device" ? (ev.calendarName || "Device Calendar") : "Private on Device";
        $("detailTitle").textContent = ev.title || "(Untitled)";

        var metaBox = $("detailMeta");
        while (metaBox.firstChild) metaBox.removeChild(metaBox.firstChild);

        var rows = [
            ["Date", formatFriendlyDate(ev.dateYmd)],
            ["Time", formatEventTimeSpan(ev)]
        ];
        if (ev.repeatRule && ev.repeatRule !== "none") {
            rows.push(["Repeats", REPEAT_LABELS[ev.repeatRule] || ev.repeatRule]);
        }
        if (ev.source === "local") {
            rows.push(["Reminder", REMINDER_LABELS[String(ev.reminderMins)] || "No reminder"]);
        }
        if (ev.location) rows.push(["Location", ev.location]);
        if (ev.notes) rows.push(["Notes", ev.notes]);

        for (var i = 0; i < rows.length; i++) {
            var r = document.createElement("div");
            r.className = "detail-meta-row";
            var k = document.createElement("span");
            k.className = "detail-meta-key";
            k.textContent = rows[i][0];
            var v = document.createElement("span");
            v.className = "detail-meta-val";
            v.textContent = rows[i][1];
            r.appendChild(k);
            r.appendChild(v);
            metaBox.appendChild(r);
        }

        var canModify = !ev.readOnly && (ev.source === "local" || state.hasWrite);
        $("btnDetailDelete").style.display = canModify ? "inline-block" : "none";
        $("btnDetailEdit").style.display = canModify ? "inline-block" : "none";

        openModal("detailModal");
    }

    function startNewEventForDate(ymd) {
        editingEventId = "";
        $("tabAddLabel").textContent = "Add";
        $("btnSaveLabel").textContent = "Save Event";
        $("btnCancelEdit").style.display = "none";
        $("inputTitle").value = "";
        $("inputDate").value = ymd || selectedYmd;
        $("toggleAllDay").checked = false;
        $("timeFieldsRow").style.display = "flex";
        $("inputStartTime").value = "09:00";
        $("inputEndTime").value = "10:00";
        $("selectCategory").value = "personal";
        $("selectReminder").value = "10";
        $("selectRepeat").value = "none";
        $("selectTargetCal").disabled = false;
        $("selectTargetCal").value = "local";
        $("inputLocation").value = "";
        $("inputNotes").value = "";
        switchTab("tab-add");
    }

    function startEditEvent(ev) {
        editingEventId = ev.id || "";
        $("tabAddLabel").textContent = "Edit";
        $("btnSaveLabel").textContent = "Update Event";
        $("btnCancelEdit").style.display = "inline-block";
        $("inputTitle").value = ev.title || "";
        $("inputDate").value = ev.baseDateYmd || ev.dateYmd || selectedYmd;
        $("toggleAllDay").checked = !!ev.allDay;
        $("timeFieldsRow").style.display = ev.allDay ? "none" : "flex";
        $("inputStartTime").value = ev.startTime || "09:00";
        $("inputEndTime").value = ev.endTime || "10:00";
        $("selectCategory").value = CAT_LABELS[ev.category] ? ev.category : "personal";
        $("selectReminder").value = String(typeof ev.reminderMins === "number" ? ev.reminderMins : -1);
        $("selectRepeat").value = ev.repeatRule || "none";
        $("selectTargetCal").disabled = true;
        $("inputLocation").value = ev.location || "";
        $("inputNotes").value = ev.notes || "";
        switchTab("tab-add");
    }

    function renderJumpModal() {
        $("jumpYearLabel").textContent = String(jumpYear);
        var grid = $("jumpMonthsGrid");
        while (grid.firstChild) grid.removeChild(grid.firstChild);
        for (var m = 1; m <= 12; m++) {
            var btn = document.createElement("button");
            btn.type = "button";
            btn.className = "jump-month-btn" + (jumpYear === viewYear && m === viewMonth ? " active" : "");
            btn.textContent = MONTHS_SHORT[m - 1];
            btn.addEventListener("click", (function (monthNum) {
                return function () {
                    viewYear = jumpYear;
                    viewMonth = monthNum;
                    selectedYmd = viewYear + "-" + pad2(viewMonth) + "-01";
                    closeModal("jumpModal");
                    loadData();
                };
            })(m));
            grid.appendChild(btn);
        }
    }

    function updateSupportDisplay() {
        var coin = $("selectCryptoCoin").value;
        var entry = SUPPORT[coin] || SUPPORT.btc;
        $("cryptoBadge").textContent = entry.label;
        $("cryptoAddressDisplay").textContent = entry.address;
    }

    function copyText(text, toastMsg) {
        if (window.AndroidCalendar && window.AndroidCalendar.copyText) {
            window.AndroidCalendar.copyText(text);
        }
        showToast(toastMsg || "Copied");
    }

    function bindEvents() {
        var tabBtns = document.querySelectorAll(".tab-btn");
        for (var i = 0; i < tabBtns.length; i++) {
            tabBtns[i].addEventListener("click", function () {
                var target = this.getAttribute("data-tab");
                if (target === "tab-add" && !editingEventId && !$("inputDate").value) {
                    $("inputDate").value = selectedYmd;
                }
                switchTab(target);
            });
        }

        $("btnPrevMonth").addEventListener("click", function () {
            viewMonth--;
            if (viewMonth < 1) { viewMonth = 12; viewYear--; }
            loadData();
        });

        $("btnNextMonth").addEventListener("click", function () {
            viewMonth++;
            if (viewMonth > 12) { viewMonth = 1; viewYear++; }
            loadData();
        });

        $("btnToday").addEventListener("click", function () {
            todayDate = new Date();
            viewYear = todayDate.getFullYear();
            viewMonth = todayDate.getMonth() + 1;
            selectedYmd = toYmd(todayDate);
            loadData();
        });

        $("btnQuickAdd").addEventListener("click", function () {
            startNewEventForDate(selectedYmd);
        });

        $("btnAgendaNew").addEventListener("click", function () {
            startNewEventForDate(selectedYmd);
        });

        $("btnMonthPicker").addEventListener("click", function () {
            jumpYear = viewYear;
            renderJumpModal();
            openModal("jumpModal");
        });

        $("btnJumpYearPrev").addEventListener("click", function () {
            jumpYear--;
            renderJumpModal();
        });

        $("btnJumpYearNext").addEventListener("click", function () {
            jumpYear++;
            renderJumpModal();
        });

        $("btnJumpToday").addEventListener("click", function () {
            todayDate = new Date();
            viewYear = todayDate.getFullYear();
            viewMonth = todayDate.getMonth() + 1;
            selectedYmd = toYmd(todayDate);
            closeModal("jumpModal");
            loadData();
        });

        // Agenda filters & search
        var filterChips = document.querySelectorAll(".filter-chip");
        for (var f = 0; f < filterChips.length; f++) {
            filterChips[f].addEventListener("click", function () {
                agendaFilter = this.getAttribute("data-filter");
                for (var x = 0; x < filterChips.length; x++) {
                    filterChips[x].className = filterChips[x] === this ? "filter-chip active" : "filter-chip";
                }
                renderAgendaView();
            });
        }

        $("agendaSearch").addEventListener("input", renderAgendaView);
        $("btnClearSearch").addEventListener("click", function () {
            $("agendaSearch").value = "";
            renderAgendaView();
        });

        // Add/Edit form
        $("toggleAllDay").addEventListener("change", function () {
            $("timeFieldsRow").style.display = this.checked ? "none" : "flex";
        });

        $("btnResetForm").addEventListener("click", function () {
            startNewEventForDate(selectedYmd);
        });

        $("btnCancelEdit").addEventListener("click", function () {
            startNewEventForDate(selectedYmd);
            switchTab("tab-month");
        });

        $("eventForm").addEventListener("submit", function () {
            var targetVal = $("selectTargetCal").value || "local";
            var targetCalId = targetVal.indexOf("cal_") === 0 ? parseInt(targetVal.substring(4), 10) : -1;
            var payload = {
                id: editingEventId,
                title: $("inputTitle").value,
                dateYmd: $("inputDate").value,
                allDay: $("toggleAllDay").checked,
                startTime: $("inputStartTime").value,
                endTime: $("inputEndTime").value,
                category: $("selectCategory").value,
                reminderMins: parseInt($("selectReminder").value, 10),
                repeatRule: $("selectRepeat").value,
                location: $("inputLocation").value,
                notes: $("inputNotes").value,
                targetCalendarId: targetCalId
            };

            if (!window.AndroidCalendar || !window.AndroidCalendar.saveEvent) {
                showToast("Storage unavailable");
                return;
            }

            try {
                var res = JSON.parse(window.AndroidCalendar.saveEvent(JSON.stringify(payload)));
                if (res && res.ok) {
                    var savedDate = parseYmd(payload.dateYmd);
                    if (savedDate) {
                        selectedYmd = payload.dateYmd;
                        viewYear = savedDate.getFullYear();
                        viewMonth = savedDate.getMonth() + 1;
                    }
                    var wasEditing = !!editingEventId;
                    startNewEventForDate(selectedYmd);
                    switchTab("tab-month");
                    loadData();
                    showToast(wasEditing ? "Event updated" : "Event saved");
                } else {
                    showToast((res && res.error) ? res.error : "Could not save event");
                }
            } catch (e) {
                showToast("Could not save event");
            }
        });

        // Detail modal actions
        $("btnDetailEdit").addEventListener("click", function () {
            if (!activeDetailEvent) return;
            var ev = activeDetailEvent;
            closeModal("detailModal");
            startEditEvent(ev);
        });

        $("btnDetailDelete").addEventListener("click", function () {
            if (!activeDetailEvent || !window.AndroidCalendar) return;
            var ok = window.AndroidCalendar.deleteEvent(activeDetailEvent.id);
            closeModal("detailModal");
            if (ok) {
                loadData();
                showToast("Event deleted");
            } else {
                showToast("Could not delete event");
            }
        });

        $("btnDetailShare").addEventListener("click", function () {
            if (!activeDetailEvent || !window.AndroidCalendar) return;
            var ev = activeDetailEvent;
            var lines = [ev.title || "Event", formatFriendlyDate(ev.dateYmd) + " · " + formatEventTimeSpan(ev)];
            if (ev.location) lines.push("Location: " + ev.location);
            if (ev.notes) lines.push(ev.notes);
            window.AndroidCalendar.shareEvent(ev.title || "Event", lines.join("\n"));
        });

        // Bottom options
        $("btnTheme").addEventListener("click", function () {
            $("themeError").textContent = "";
            openModal("themeModal");
        });

        $("btnBackupSync").addEventListener("click", function () {
            renderSyncModalStats();
            openModal("syncModal");
        });

        $("btnAbout").addEventListener("click", function () {
            updateSupportDisplay();
            openModal("aboutModal");
        });

        // Sync & Preferences modal
        $("btnWeekSun").addEventListener("click", function () {
            weekStart = "sun";
            try { localStorage.setItem(STORAGE_WEEK, "sun"); } catch (ignored) {}
            if (window.AndroidCalendar && window.AndroidCalendar.saveWeekStart) window.AndroidCalendar.saveWeekStart("sun");
            renderSyncModalStats();
            renderMonthView();
        });

        $("btnWeekMon").addEventListener("click", function () {
            weekStart = "mon";
            try { localStorage.setItem(STORAGE_WEEK, "mon"); } catch (ignored) {}
            if (window.AndroidCalendar && window.AndroidCalendar.saveWeekStart) window.AndroidCalendar.saveWeekStart("mon");
            renderSyncModalStats();
            renderMonthView();
        });

        $("btnGrantCalendar").addEventListener("click", function () {
            if (window.AndroidCalendar && window.AndroidCalendar.requestCalendarAccess) {
                window.AndroidCalendar.requestCalendarAccess();
            }
        });

        $("btnExportIcs").addEventListener("click", function () {
            if (window.AndroidCalendar && window.AndroidCalendar.exportIcs) {
                window.AndroidCalendar.exportIcs();
            }
        });

        $("btnImportIcs").addEventListener("click", function () {
            if (window.AndroidCalendar && window.AndroidCalendar.importIcs) {
                window.AndroidCalendar.importIcs();
            }
        });

        // Theme modal (Default + HEX only)
        $("themeHex").addEventListener("input", function () {
            var h = validHex(this.value);
            if (h) {
                $("themePreview").style.backgroundColor = h;
                $("themeError").textContent = "";
            }
        });

        $("btnThemeReset").addEventListener("click", function () {
            applyTheme(DEFAULT_THEME, true);
            $("themeError").textContent = "";
            closeModal("themeModal");
            showToast("Default theme restored");
        });

        $("btnThemeApply").addEventListener("click", function () {
            var h = validHex($("themeHex").value);
            if (!h) {
                $("themeError").textContent = "Enter a valid 6-digit HEX code like #F43F5E.";
                return;
            }
            applyTheme(h, true);
            $("themeError").textContent = "";
            closeModal("themeModal");
            showToast("Theme updated to " + h);
        });

        // About & Support modal
        $("selectCryptoCoin").addEventListener("change", updateSupportDisplay);
        $("btnCopyCryptoAddress").addEventListener("click", function () {
            copyText($("cryptoAddressDisplay").textContent, "Address copied");
        });
        $("btnVisitRepo").addEventListener("click", function () {
            if (window.AndroidCalendar && window.AndroidCalendar.openRepository) {
                window.AndroidCalendar.openRepository();
            }
        });

        // Close buttons & backdrop dismiss
        var closeBtns = document.querySelectorAll("[data-close]");
        for (var c = 0; c < closeBtns.length; c++) {
            closeBtns[c].addEventListener("click", function () {
                closeModal(this.getAttribute("data-close"));
            });
        }
        var overlays = document.querySelectorAll(".modal-overlay");
        for (var o = 0; o < overlays.length; o++) {
            overlays[o].addEventListener("click", function (e) {
                if (e.target === this) closeModal(this.id);
            });
        }
    }

    window.nativeReady = function (themeColor, savedWeekStart) {
        if (themeColor) applyTheme(themeColor, false);
        if (savedWeekStart === "mon" || savedWeekStart === "sun") {
            weekStart = savedWeekStart;
        }
        loadData();
    };

    function init() {
        var savedTheme = DEFAULT_THEME;
        try {
            savedTheme = localStorage.getItem(STORAGE_THEME) || DEFAULT_THEME;
            var w = localStorage.getItem(STORAGE_WEEK);
            if (w === "mon" || w === "sun") weekStart = w;
        } catch (ignored) {}

        if (window.AndroidCalendar) {
            try {
                if (window.AndroidCalendar.getThemeColor) {
                    savedTheme = window.AndroidCalendar.getThemeColor() || savedTheme;
                }
                if (window.AndroidCalendar.getWeekStart) {
                    var nw = window.AndroidCalendar.getWeekStart();
                    if (nw === "mon" || nw === "sun") weekStart = nw;
                }
            } catch (ignored) {}
        }

        applyTheme(savedTheme, false);
        $("inputDate").value = selectedYmd;
        bindEvents();
        loadData();
    }

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", init);
    } else {
        init();
    }
})();
