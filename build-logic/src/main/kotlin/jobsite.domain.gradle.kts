// <m>-domain: pure Java, building-blocks-kernel only (Foundations §1.2, R1).
plugins { id("jobsite.java-base") }

dependencies { "api"(project(":building-blocks-kernel")) }
