import ctypes as c
import subprocess


class ClientMessage(c.Structure):
    _fields_ = [('type', c.c_int), ('serial', c.c_ulong), ('send', c.c_int),
                ('display', c.c_void_p), ('window', c.c_ulong), ('message', c.c_ulong),
                ('format', c.c_int), ('data', c.c_long * 5)]


def close_window(window, pid):
    if int(subprocess.check_output(['xdotool','getwindowpid',str(window)])) != pid:
        raise RuntimeError('Window owner changed')
    x = c.CDLL('libX11.so.6')
    x.XOpenDisplay.restype = c.c_void_p
    display = c.c_void_p(x.XOpenDisplay(None))
    if not display.value:
        raise RuntimeError('Missing X11 display')
    try:
        event = ClientMessage(type=33, display=display, window=window, format=32)
        event.message = x.XInternAtom(display, b'WM_PROTOCOLS', 0)
        event.data[0] = x.XInternAtom(display, b'WM_DELETE_WINDOW', 0)
        buffer = (c.c_long * 24)()
        c.memmove(buffer, c.byref(event), c.sizeof(event))
        if not x.XSendEvent(display, c.c_ulong(window), 0, 0, c.byref(buffer)):
            raise RuntimeError('WM_DELETE_WINDOW failed')
        x.XSync(display, 0)
    finally:
        x.XCloseDisplay(display)


if __name__ == '__main__':
    import sys
    main, owner = map(int, sys.argv[1:])
    windows = subprocess.check_output(['xdotool','search','--onlyvisible','--pid',str(owner)]).split()
    for other in map(int,windows):
        if other != main:
            close_window(other,owner)
    close_window(main,owner)
