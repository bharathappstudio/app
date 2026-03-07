![Echo1](https://github.com/user-attachments/assets/0c58e702-1c4d-4f49-acac-ef43d92b5006)5




curl http://localhost:8080/v1/chat/completions \
-H "Content-Type: application/json" \
-d '{"model":"local-model","messages":[{"role":"user","content":"hello"}]}'



./build/bin/llama-server -m /home/asus-s14/Downloads/LLM/chatgpt-5-q8_0.gguf --host 0.0.0.0 --port 8080


