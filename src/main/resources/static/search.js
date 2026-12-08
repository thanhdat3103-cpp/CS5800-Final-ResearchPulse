const form = document.querySelector("#search");
const statusLine = document.querySelector("#status");
const result = document.querySelector("#result");
function element(tag, text, parent) {
    const item = document.createElement(tag);
    item.textContent = text;
    parent.append(item);
    return item;
}
function show(resultSet) {
    element("h2", "Ranked publications", result);
    element("p", resultSet.summary, result);
    for (const pub of resultSet.publications) {
        const row = element("article", "", result);
        element("strong", pub.title, row);
        element("small", (pub.year ?? "Unknown year") + " · " + pub.citations + " citations · ", row);
        if (pub.id.startsWith("https://openalex.org/")) {
            element("a", pub.id, row).href = pub.id;
        } else {
            element("small", pub.id, row);
        }
    }
    element("h2", "Publication years", result);
    const table = element("table", "", result);
    const header = element("tr", "", table);
    element("th", "Year", header); element("th", "Works", header);
    for (const [year, count] of Object.entries(resultSet.years)) {
        const row = element("tr", "", table);
        element("td", year, row); element("td", count, row);
    }
}
let generation = 0;
async function follow(id) {
    const token = ++generation;
    result.replaceChildren();
    try {
        for (;;) {
            const res = await fetch("/api/searches/" + encodeURIComponent(id));
            if (!res.ok) throw Error("Could not retrieve this job (HTTP " + res.status + ").");
            const job = await res.json();
            if (generation !== token) return;
            statusLine.textContent = "Job " + id + " · " + job.status + (job.source ? " · " + job.source : "");
            if (job.status === "FAILED") { element("p", job.error, result); return; }
            if (job.status === "COMPLETED") { show(job.analysis); return; }
            await new Promise(resolve => setTimeout(resolve, 1000));
        }
    } catch (error) { if (generation === token) statusLine.textContent = error.message; }
}
form.addEventListener("submit", async event => {
    event.preventDefault();
    ++generation;
    result.replaceChildren();
    statusLine.textContent = "Submitting…";
    form.querySelector("button").disabled = true;
    try {
        const res = await fetch("/api/searches", {method:"POST", headers:{"Content-Type":"application/json"},
            body:JSON.stringify(Object.fromEntries(new FormData(form)))});
        if (!res.ok) throw Error("Search request failed (HTTP " + res.status + ").");
        const {id} = await res.json();
        history.replaceState(null, "", "?job=" + encodeURIComponent(id));
        follow(id);
    } catch (error) { statusLine.textContent = error.message; }
    finally { form.querySelector("button").disabled = false; }
});
const previous = new URLSearchParams(location.search).get("job");
if (previous) follow(previous);
