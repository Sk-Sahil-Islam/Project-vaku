import requests

url = "https://refactored-robot-v6v9p7657wg5f6xvx-8000.app.github.dev/auth/login"

# with open("/workspaces/Project-vaku/backend/content/image_10.jpg", "rb") as f1, \
#      open("/workspaces/Project-vaku/backend/content/image_20.jpg", "rb") as f2:

#     files = [
#         ("files", ("image_10.jpg", f1, "image/jpeg")),
#         ("files", ("image_20.jpg", f2, "image/jpeg")),
#     ]

json = {
    'username': 'pasdsdfdfddesk',
    'password': '123sssfda'
}
response = requests.post(url, json=json)


# print(response.status_code)
print(response.json())
# print(response)