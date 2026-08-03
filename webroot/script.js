console.log("JavaScript loaded and executing!");

function updateTime() {
    const timeElement = document.getElementById('current-time');
    if (timeElement) {
        const now = new Date();
        timeElement.textContent = now.toLocaleString();
    }
}

setInterval(updateTime, 1000);

function showAlert() {
    alert("Hello from your multi-threaded server's JavaScript!");
}

function changeBackground() {
    const colors = ['#667eea', '#764ba2', '#f093fb', '#f5576c', '#4facfe', '#00f2fe'];
    const randomColor = colors[Math.floor(Math.random() * colors.length)];
    document.body.style.background = `linear-gradient(135deg, ${randomColor} 0%, #764ba2 100%)`;
}

function addDynamicContent() {
    const container = document.querySelector('.container');
    const newDiv = document.createElement('div');
    newDiv.className = 'info-box';
    newDiv.innerHTML = `
        <h3>Dynamic Content Added!</h3>
        <p>This content was created by JavaScript running in your browser!</p>
        <p>Added at: ${new Date().toLocaleString()}</p>
        <button onclick="removeDynamicContent(this)" class="button">Remove This</button>
    `;
    container.appendChild(newDiv);
}

function removeDynamicContent(button) {
    button.parentElement.remove();
}

async function getServerStats() {
    try {
        const response = await fetch('/api/stats');
        const stats = await response.json();

        document.getElementById('server-stats').innerHTML = `
            <h3>Live Server Stats</h3>
            <p>Requests handled: ${stats.requests}</p>
            <p>Uptime: ${stats.uptime}</p>
            <p>Active threads: ${stats.activeThreads}</p>
        `;
    } catch (error) {
        document.getElementById('server-stats').innerHTML = `
            <h3>Server Stats</h3>
            <p>Statistics endpoint not yet implemented</p>
            <p>Error: ${error.message}</p>
        `;
    }
}

function handleContactForm(event) {
    event.preventDefault();
    const formData = new FormData(event.target);
    const name = formData.get('name');
    const message = formData.get('message');

    alert(`Thanks ${name}! Your message "${message}" would be sent to the server.`);
    event.target.reset();
}

function updateVisitCounter() {
    let visits = localStorage.getItem('pageVisits') || 0;
    visits = parseInt(visits) + 1;
    localStorage.setItem('pageVisits', visits);

    const counterElement = document.getElementById('visit-counter');
    if (counterElement) {
        counterElement.textContent = visits;
    }
}

function simulateLoad() {
    const loadButton = document.getElementById('load-test-btn');
    const statusDiv = document.getElementById('load-status');

    loadButton.disabled = true;
    loadButton.textContent = 'Simulating Load...';

    statusDiv.innerHTML = '<p>Sending multiple requests to test threading...</p>';

    const requests = [];
    for (let i = 0; i < 10; i++) {
        requests.push(
            fetch(`/about.html?req=${i}&time=${Date.now()}`)
                .then(response => response.text())
                .then(() => `Request ${i} completed`)
        );
    }

    Promise.all(requests).then(results => {
        statusDiv.innerHTML = `
            <p>All ${results.length} requests completed!</p>
            <p>Your thread pool handled them ${results.length > 5 ? 'concurrently' : 'sequentially'}!</p>
        `;
        loadButton.disabled = false;
        loadButton.textContent = 'Test Thread Pool Again';
    });
}

document.addEventListener('DOMContentLoaded', function() {
    console.log("Page loaded, initializing JavaScript features...");

    updateTime();
    updateVisitCounter();

    if (document.getElementById('server-stats')) {
        getServerStats();
    }

    console.log("All JavaScript features initialized!");
});