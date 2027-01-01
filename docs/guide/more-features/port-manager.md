# Port Manager

Enable **Advanced features** under **Toolbox → About**, then open **Toolbox → Port Manager**.

![Check a port and review runtime ranges](../screenshots/ports.jpg)

## Check a local service

1. Preview a server project. Find it by name and port under **This App**, then open its URL to check the response. Switch to **Other apps** for services outside the builder.
2. Under **Port check**, enter a number from 1024 to 65535 and tap **Check Now**. This tests whether the device can bind the port without reserving it.
3. To find a free port, expand **Port Ranges** and tap the runtime. Update the project, restart it and compare the listening address in the log.

## Resolve a port conflict

To keep both projects running, enable **Auto Assign Port** in the project or choose a different free port. For a fixed port, **Alert Port In Use** leaves the existing service running. **Auto Kill Occupying Process** attempts to stop it.
