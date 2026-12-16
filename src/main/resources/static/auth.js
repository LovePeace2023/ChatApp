// Shared by login.html, register.html and index.html.

// Read the CSRF token from its cookie (see SecurityConfig, step 4).
function csrfToken() {
  var match = /(?:^|; )XSRF-TOKEN=([^;]*)/.exec(document.cookie);
  return match ? decodeURIComponent(match[1]) : "";
}

// POST form fields to the server, with the CSRF token in a header.
function postForm(url, fields) {
  return fetch(url, {
    method: "POST",
    headers: { "X-XSRF-TOKEN": csrfToken() },
    body: new URLSearchParams(fields || {})
  });
}

function logIn(username, password) {
  return postForm("login", { username: username, password: password }).then(function (response) {
    if (response.status === 401) { throw new Error("Wrong username or password."); }
    if (response.status === 429) { return response.text().then(function (reason) { throw new Error(reason); }); }
    if (!response.ok) { throw new Error("Could not log in (error " + response.status + "). Refresh the page and try again."); }
    location.href = "./";  // go to the chat page
  });
}

function register(username, password) {
  return postForm("register", { username: username, password: password }).then(function (response) {
    if (!response.ok) {
      return response.text().then(function (reason) {
        var known = [400, 409, 429].includes(response.status);
        throw new Error(known && reason ? reason : "Could not create the account (error " + response.status + ").");
      });
    }
    return logIn(username, password);
  });
}

// Connect the form on the page to logIn or register, and show any error above the button.
function setUpAccountForm(action) {
  document.getElementById("accountForm").addEventListener("submit", function (event) {
    event.preventDefault();
    var error = document.getElementById("error");
    var button = document.getElementById("submitButton");
    error.textContent = "";
    button.disabled = true;
    action(document.getElementById("username").value.trim(), document.getElementById("password").value)
      .catch(function (e) {
        error.textContent = e.message;
        button.disabled = false;
      });
  });
}
