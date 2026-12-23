// <m>-contracts: JDK + building-blocks-kernel only (Foundations §1.2, R3).
plugins { id("jobsite.java-base") }

dependencies { "api"(project(":building-blocks-kernel")) }
