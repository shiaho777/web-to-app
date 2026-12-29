import os
import runpy
import socket
import sys

port = int(os.environ["WEBTOAPP_PORT"])
entry = os.path.abspath(sys.argv[1])
original = socket.socket.bind


def bind(server, address):
    if server.family == socket.AF_INET and server.type == socket.SOCK_STREAM and isinstance(address, tuple):
        result = original(server, ("127.0.0.1", port))
        socket.socket.bind = original
        return result
    return original(server, address)


socket.socket.bind = bind
sys.argv = sys.argv[1:]
sys.path[0] = os.path.dirname(entry)
runpy.run_path(entry, run_name="__main__")
