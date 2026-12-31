function desktopAppearance(theme) {
    const night = theme?.mode === 'DARK' || (theme?.mode !== 'LIGHT' && matchMedia('(prefers-color-scheme: dark)').matches)
    const roles = (night ? theme?.dark : theme?.light) || {}
    const tones = {night}
    for (const [key,value] of Object.entries(roles)) {
        if (Number.isInteger(value)) tones[key] = '#' + (value & 0xffffff).toString(16).padStart(6,'0')
    }
    return tones
}
