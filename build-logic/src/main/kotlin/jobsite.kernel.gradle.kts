// building-blocks-kernel and building-blocks-application: JDK only (Foundations §1.2, §5).
plugins { id("jobsite.java-base") }

if (name == "building-blocks-application") {
  dependencies { "api"(project(":building-blocks-kernel")) }
}
