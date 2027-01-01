# Runtime & Dependencies

Enable **Advanced features** under **Toolbox → About**, then open **Toolbox → Runtime Manager**.

![Select runtime components to install](../screenshots/runtimes.jpg)

## Install what the project needs

1. Find the required entry under **Components** and tap **Install**. PHP, Node.js and Python have individual runtimes. Go projects need the Go toolchain.
2. For WordPress, tap **WordPress kit** and check PHP Runtime, WordPress Core and SQLite Database Plugin. Use **Batch install** for multiple environments.
3. For stalled downloads, try another **Download Mirror**. Refresh the screen after installation. Only the components you need have to be ready.
4. Preview the project again. If it reports a missing package, check the dependency manifest and install tools in [Local Build Environment](./linux-environment) as needed.

Check disk usage under **Storage & projects**. Check which projects still need a shared component before removing it. See [runtime troubleshooting](../config/runtimes).
