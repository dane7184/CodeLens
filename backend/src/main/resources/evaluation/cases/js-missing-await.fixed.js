async function loadUser(id) {
  const response = await fetch(`/api/users/${id}`);
  return response.json();
}

async function greet(id) {
  const user = await loadUser(id);
  return `Hello, ${user.name}!`;
}

module.exports = { greet };
