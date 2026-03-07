![Echo1](https://github.com/user-attachments/assets/0c58e702-1c4d-4f49-acac-ef43d92b5006)




cd build
export LD_LIBRARY_PATH=$PWD/bin:$LD_LIBRARY_PATH
./bin/llama-server -m /home/asus-s14/Downloads/LLM/chatgpt-5-q8_0.gguf --host 0.0.0.0 --port 8080 -c 2048


ngrok http 8080


