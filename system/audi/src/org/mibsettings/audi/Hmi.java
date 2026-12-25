/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.mibsettings.audi;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.atip.hmi.HMIService;
import de.audi.atip.hmi.event.RunnableEvent;

/** The way back to the HMI's event thread, the only one that may touch widgets. */
final class Hmi {
    static HMIService service;
    private static IFrameworkAccess framework;

    private Hmi() {
    }

    /** The system module starts before the others: the service may not be there yet, then later() asks again. */
    static void use(IFrameworkAccess access) {
        framework = access;
        HMIService now = access.getHMIService();
        if (now != null) {
            service = now;
        }
    }

    static void later(Runnable r, long ms) {
        if (service == null) {
            use(framework);
        }
        service.getEventDispatcher().postEvent(new RunnableEvent(r), ms);
    }

    static void later(Runnable r) {
        service.getEventDispatcher().postEvent(new RunnableEvent(r));
    }
}
