// Adds the MEMBERS (comma-separated names) to the current book besides its owner, or removes them
// all when MEMBERS is empty. The app has no way to bring in a second user on a single device, so
// this writes to the Firestore emulator, and the app picks it up through its book listener.
// It runs on the host, "Bearer owner" is the emulator's built-in admin token.
const root = 'http://127.0.0.1:8080/v1/projects/budgetplus-ui-tests/databases/(default)/documents'
const headers = { 'Authorization': 'Bearer owner', 'Content-Type': 'application/json' }

function send(method, path, body) {
    const response = http.request(root + path, { method: method, headers: headers, body: JSON.stringify(body) })
    if (!response.ok) throw new Error(method + ' ' + path + ' failed: ' + response.status + ' ' + response.body)
    return json(response.body)
}

const names = (typeof MEMBERS === 'undefined' ? '' : MEMBERS).split(',').filter(function (name) { return name })

names.forEach(function (name) {
    const id = 'ui-test-' + name
    send('PATCH', '/users/' + id, { fields: { id: { stringValue: id }, name: { stringValue: name } } })
})

// Earlier flows and retries leave the books of other users behind, the newest one is in use.
const books = send('POST', ':runQuery', {
    structuredQuery: {
        from: [{ collectionId: 'books' }],
        where: { fieldFilter: { field: { fieldPath: 'name' }, op: 'EQUAL', value: { stringValue: 'UI Test Book' } } }
    }
})
    .filter(function (row) { return row.document })
    .map(function (row) { return row.document })
    .sort(function (a, b) { return Number(b.fields.createdOn.integerValue) - Number(a.fields.createdOn.integerValue) })

// When cleaning up a flow that failed before it had a book, there's nothing to do. Don't throw, or
// it hides the flow's own error.
if (!books.length && names.length) throw new Error('UI Test Book not found')

if (books.length) {
    const ids = [books[0].fields.ownerId.stringValue].concat(names.map(function (name) { return 'ui-test-' + name }))
    send('PATCH', '/books/' + books[0].name.split('/').pop() + '?updateMask.fieldPaths=authors', {
        fields: { authors: { arrayValue: { values: ids.map(function (id) { return { stringValue: id } }) } } }
    })
}
