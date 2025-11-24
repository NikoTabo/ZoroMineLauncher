package zoro;

import java.io.Serializable;
import java.util.ArrayList;

public class ModExceptionList implements Serializable {
    private ArrayList<String> exceptions;
    private final long serialVersionUID = 1L;

    public ModExceptionList(){
        this.exceptions = new ArrayList<>();
    }

    public void addException(String ex){
        exceptions.add(ex);
    }

    public void setExceptions(ArrayList<String> ex){
        this.exceptions = ex;
    }

    public ArrayList<String> getExceptions() {
        return exceptions;
    }
}
